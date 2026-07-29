package com.nylg.zziiaiagent.agent.stream;

import com.nylg.zziiaiagent.agent.model.AgentState;
import com.nylg.zziiaiagent.agent.model.SseEventType;
import com.nylg.zziiaiagent.agent.model.StepResult;
import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import com.nylg.zziiaiagent.agent.session.UserAnswer;
import com.nylg.zziiaiagent.agent.sse.AgentSseHelper;
import com.nylg.zziiaiagent.agent.zziiManus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * zziiManus 流式执行编排器：负责校验、主循环、用户交互与收尾。
 * 将原先 executeStreamWithSession 中的长方法拆分为职责清晰的小步骤。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ManusStreamExecutor {

    private final AgentSessionManager sessionManager;
    private final AgentSseHelper sseHelper;

    public void execute(zziiManus agent, String userPrompt, String sessionId, SseEmitter sseEmitter) {
        try {
            if (!validatePreconditions(agent, userPrompt, sseEmitter)) {
                return;
            }

            agent.setState(AgentState.RUNNING);
            agent.getMessageList().add(new UserMessage(userPrompt));
            sseHelper.sendEvent(sseEmitter, SseEventType.SESSION_ID, sessionId);

            runMainLoop(agent, sessionId, sseEmitter);
        } catch (Exception e) {
            agent.setState(AgentState.ERROR);
            log.error("执行代理错误", e);
            sseHelper.sendRaw(sseEmitter, "执行代理错误：" + e.getMessage());
            sseHelper.completeSafely(sseEmitter);
        } finally {
            agent.cleanupSessionResources(sessionId);
        }
    }

    private boolean validatePreconditions(zziiManus agent, String userPrompt, SseEmitter sseEmitter) {
        if (agent.getState() != AgentState.IDLE) {
            sseHelper.sendRaw(sseEmitter, "错误：无法根据当前状态运行代理：" + agent.getState());
            sseHelper.completeSafely(sseEmitter);
            return false;
        }
        if (userPrompt == null || userPrompt.trim().isEmpty()) {
            sseHelper.sendRaw(sseEmitter, "错误：无法使用空的提示词运行代理");
            sseHelper.completeSafely(sseEmitter);
            return false;
        }
        return true;
    }

    private void runMainLoop(zziiManus agent, String sessionId, SseEmitter sseEmitter) {
        boolean isDoneSent = false;

        for (int i = 0; i < agent.getMaxSteps() && agent.getState() != AgentState.FINISHED; i++) {
            if (sessionManager.shouldStop(sessionId)) {
                handleStopped(sseEmitter);
                return;
            }

            int stepNumber = i + 1;
            agent.setCurrentStep(stepNumber);
            log.info("Executing step {}/{}", stepNumber, agent.getMaxSteps());

            StepResult stepResult = agent.executeStep();

            if (sessionManager.shouldStop(sessionId)) {
                handleStopped(sseEmitter);
                return;
            }

            LoopAction action = processStepResult(agent, sessionId, sseEmitter, stepNumber, stepResult);
            if (action == LoopAction.STOP) {
                return;
            }
            if (action == LoopAction.CONTINUE) {
                continue;
            }
            if (action == LoopAction.DONE) {
                isDoneSent = true;
                break;
            }
        }

        finalizeStream(agent, sessionId, sseEmitter, isDoneSent);
    }

    private LoopAction processStepResult(zziiManus agent, String sessionId, SseEmitter sseEmitter,
                                         int stepNumber, StepResult stepResult) {
        if (stepResult.hasThought()) {
            if (!sseHelper.sendEvent(sseEmitter, SseEventType.THOUGHT, stepResult.getThoughtContent())) {
                return LoopAction.STOP;
            }
            log.debug("发送思考内容到前端");
        }

        if (stepResult.isAwaitingUser()) {
            return handleAskUser(agent, sessionId, sseEmitter, stepResult.getUserQuestion())
                    ? LoopAction.CONTINUE
                    : LoopAction.STOP;
        }

        if (stepResult.isFinalAnswer()) {
            log.info("AI已给出最终答案，结束循环");
            if (sseHelper.sendEvent(sseEmitter, SseEventType.DONE)) {
                sseHelper.completeSafely(sseEmitter);
            }
            agent.setState(AgentState.FINISHED);
            return LoopAction.DONE;
        }

        if (stepResult.isTerminated()) {
            log.info("任务已终止工具结束");
            agent.setState(AgentState.FINISHED);
            if (!sseHelper.sendStep(sseEmitter, stepNumber, stepResult.getDisplayMessage())) {
                return LoopAction.STOP;
            }
            if (sseHelper.sendEvent(sseEmitter, SseEventType.DONE)) {
                sseHelper.completeSafely(sseEmitter);
            }
            return LoopAction.DONE;
        }

        if (stepResult.isFailed()) {
            log.warn("步骤执行失败: {}", stepResult.getMessage());
        }

        if (sessionManager.shouldStop(sessionId)) {
            handleStopped(sseEmitter);
            return LoopAction.STOP;
        }

        if (!sseHelper.sendStep(sseEmitter, stepNumber, stepResult.getDisplayMessage())) {
            return LoopAction.STOP;
        }

        return LoopAction.PROCEED;
    }

    private boolean handleAskUser(zziiManus agent, String sessionId, SseEmitter sseEmitter, String question) {
        UserAnswer userAnswer = sessionManager.createPendingQuestion(sessionId);

        if (!sseHelper.sendEvent(sseEmitter, SseEventType.WAITING_FOR_USER, question)) {
            sessionManager.removePendingAnswer(sessionId);
            return false;
        }

        log.info("等待用户回答: {}", question);
        String answer = userAnswer.waitForAnswer(sessionManager.getUserAnswerTimeoutMs());

        if (sessionManager.shouldStop(sessionId) || userAnswer.isCancelled()) {
            log.info("等待用户回答期间会话已停止: {}", sessionId);
            sessionManager.removePendingAnswer(sessionId);
            handleStopped(sseEmitter);
            return false;
        }

        sessionManager.removePendingAnswer(sessionId);

        if (answer != null && !answer.isEmpty()) {
            String feedbackMessage = String.format("[用户反馈] %s\n用户回答: %s", question, answer);
            agent.getMessageList().add(new UserMessage(feedbackMessage));
            if (!sseHelper.sendEvent(sseEmitter, SseEventType.USER_ANSWER_RECEIVED, answer)) {
                return false;
            }
            log.info("收到用户回答，继续执行");
            return true;
        }

        String feedbackMessage = String.format("[用户反馈] %s\n用户回答: 用户超时未回答", question);
        agent.getMessageList().add(new UserMessage(feedbackMessage));
        if (!sseHelper.sendEvent(sseEmitter, SseEventType.USER_ANSWER_TIMEOUT)) {
            return false;
        }
        log.info("用户回答超时，继续执行");
        return true;
    }

    private void handleStopped(SseEmitter sseEmitter) {
        log.info("检测到停止信号，终止执行");
        sseHelper.sendEvent(sseEmitter, SseEventType.STOPPED, "用户已停止生成");
        sseHelper.completeSafely(sseEmitter);
    }

    private void finalizeStream(zziiManus agent, String sessionId, SseEmitter sseEmitter, boolean isDoneSent) {
        if (agent.getCurrentStep() >= agent.getMaxSteps() && agent.getState() != AgentState.FINISHED) {
            agent.setState(AgentState.FINISHED);
            sseHelper.sendRaw(sseEmitter, "执行结束：达到最大步骤（" + agent.getMaxSteps() + "）");
        }

        if (!isDoneSent && !sessionManager.shouldStop(sessionId)) {
            sseHelper.sendEvent(sseEmitter, SseEventType.DONE);
            sseHelper.completeSafely(sseEmitter);
        }
    }

    private enum LoopAction {
        PROCEED,
        CONTINUE,
        DONE,
        STOP
    }
}
