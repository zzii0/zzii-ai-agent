package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.AgentState;
import com.nylg.zziiaiagent.agent.prompt.ManusPromptProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.Executor;

/**
 * zziiManus 是一个全能AI助手代理实现，继承自 {@link InteractiveAgent}。
 * 它能够根据用户需求智能选择是否调用工具（本地或MCP工具），
 * 支持多轮对话、交互式询问（ASK_USER）、流式响应（SSE）以及循环检测。
 * 该类为原型作用域（Prototype），每次请求都创建独立实例，确保会话隔离。
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
@Slf4j
public class zziiManus extends InteractiveAgent {

    public zziiManus(ToolCallback[] sharedTools,
                     ChatClient sharedChatClient,
                     ManusPromptProvider manusPromptProvider,
                     @Qualifier("agentTaskExecutor") Executor agentTaskExecutor) {
        super(sharedTools, agentTaskExecutor);
        this.setName("zziiManus");
        this.setSystemPrompt(manusPromptProvider.getSystemPrompt());
        this.setNextStepPrompt(manusPromptProvider.getNextStepPrompt());
        this.setMaxSteps(20);

        this.setChatClient(sharedChatClient);

        log.info("zziiManus 实例创建完成（原型作用域，会话隔离）");
    }

    /**
     * 核心执行方法，通过SSE流式处理用户请求。
     */
    @Override
    protected void executeStreamWithSession(String userPrompt, String sessionId, SseEmitter sseEmitter) {
        try {
            // ==================== 1. 初始校验 ====================
            try {
                if (this.getState() != AgentState.IDLE) {
                    sseEmitter.send("错误：无法根据当前状态运行代理：" + this.getState());
                    sseEmitter.complete();
                    return;
                }
                if (userPrompt == null || userPrompt.trim().isEmpty()) {
                    sseEmitter.send("错误：无法使用空的提示词运行代理");
                    sseEmitter.complete();
                    return;
                }
            } catch (Exception e) {
                sseEmitter.completeWithError(e);
                return;
            }

            // ==================== 2. 初始化运行状态 ====================
            this.setState(AgentState.RUNNING);
            getMessageList().add(new UserMessage(userPrompt));

            sseEmitter.send("[SESSION_ID]" + sessionId);

            // ==================== 3. 主循环 ====================
            boolean isDoneSent = false;
            for (int i = 0; i < getMaxSteps() && getState() != AgentState.FINISHED; i++) {
                if (shouldStop(sessionId)) {
                    handleStopped(sessionId, sseEmitter);
                    return;
                }

                int stepNumber = i + 1;
                setCurrentStep(stepNumber);
                log.info("Executing step {}/{}", stepNumber, getMaxSteps());

                String stepResult = step();

                if (shouldStop(sessionId)) {
                    handleStopped(sessionId, sseEmitter);
                    break;
                }

                // 发送思考内容
                String thoughtContent = getThoughtContent();
                if (thoughtContent != null && !thoughtContent.trim().isEmpty()) {
                    if (!sendSseSafely(sseEmitter, "[THOUGHT]" + thoughtContent)) {
                        break;
                    }
                    log.debug("发送思考内容到前端: {}", thoughtContent);
                }

                // 处理 [ASK_USER]
                Message lastMessage = getMessageList().get(getMessageList().size() - 1);
                if (lastMessage instanceof AssistantMessage assistantMessage) {
                    String question = extractQuestion(assistantMessage.getText());
                    if (question != null) {
                        if (!handleAskUser(sessionId, sseEmitter, question)) {
                            break;
                        }
                        continue;
                    }
                }

                // 最终回答（无需行动）
                if (stepResult != null && stepResult.contains("无需行动")) {
                    log.info("AI已给出最终答案，结束循环");
                    if (sendSseSafely(sseEmitter, "[DONE]")) {
                        completeSseSafely(sseEmitter);
                        isDoneSent = true;
                    }
                    setState(AgentState.FINISHED);
                    break;
                }

                if (shouldStop(sessionId)) {
                    handleStopped(sessionId, sseEmitter);
                    break;
                }

                if (!sendSseSafely(sseEmitter, "Step " + (i + 1) + ": " + stepResult)) {
                    break;
                }
            }

            // ==================== 4. 收尾 ====================
            if (getCurrentStep() >= getMaxSteps() && getState() != AgentState.FINISHED) {
                setState(AgentState.FINISHED);
                sendSseSafely(sseEmitter, "执行结束：达到最大步骤（" + getMaxSteps() + "）");
            }

            if (!isDoneSent && !shouldStop(sessionId)) {
                sendSseSafely(sseEmitter, "[DONE]");
                completeSseSafely(sseEmitter);
            }

        } catch (Exception e) {
            setState(AgentState.ERROR);
            log.error("执行代理错误", e);
            try {
                sseEmitter.send("执行代理错误：" + e.getMessage());
                sseEmitter.complete();
            } catch (Exception ex) {
                sseEmitter.completeWithError(ex);
            }
        } finally {
            // 校验失败提前 return、正常结束、异常、停止 均会走到这里，保证注销 emitter
            cleanupSessionResources(sessionId);
        }
    }

    /**
     * 处理向用户提问并阻塞等待回答。
     *
     * @return true 表示可继续主循环；false 表示应终止（停止/发送失败）
     */
    private boolean handleAskUser(String sessionId, SseEmitter sseEmitter, String question) {
        UserAnswer userAnswer = createPendingQuestion(sessionId);

        if (!sendSseSafely(sseEmitter, "[WAITING_FOR_USER]" + question)) {
            removePendingAnswer(sessionId);
            return false;
        }

        log.info("等待用户回答: {}", question);
        String answer = userAnswer.waitForAnswer(USER_ANSWER_TIMEOUT_MS);

        // 停止信号优先：取消/停止时不按超时逻辑继续跑任务
        if (shouldStop(sessionId) || userAnswer.isCancelled()) {
            log.info("等待用户回答期间会话已停止: {}", sessionId);
            removePendingAnswer(sessionId);
            handleStopped(sessionId, sseEmitter);
            return false;
        }

        removePendingAnswer(sessionId);

        if (answer != null && !answer.isEmpty()) {
            String feedbackMessage = String.format("[用户反馈] %s\n用户回答: %s", question, answer);
            getMessageList().add(new UserMessage(feedbackMessage));
            if (!sendSseSafely(sseEmitter, "[USER_ANSWER_RECEIVED]" + answer)) {
                return false;
            }
            log.info("收到用户回答，继续执行");
            return true;
        }

        String feedbackMessage = String.format("[用户反馈] %s\n用户回答: 用户超时未回答", question);
        getMessageList().add(new UserMessage(feedbackMessage));
        if (!sendSseSafely(sseEmitter, "[USER_ANSWER_TIMEOUT]")) {
            return false;
        }
        log.info("用户回答超时，继续执行");
        return true;
    }

    private void handleStopped(String sessionId, SseEmitter sseEmitter) {
        log.info("检测到停止信号，终止执行: {}", sessionId);
        sendSseSafely(sseEmitter, "[STOPPED]用户已停止生成");
        completeSseSafely(sseEmitter);
    }

    private boolean sendSseSafely(SseEmitter sseEmitter, String data) {
        try {
            sseEmitter.send(data);
            return true;
        } catch (Exception e) {
            log.warn("SSE发送失败，可能已停止: {}", e.getMessage());
            return false;
        }
    }

    private void completeSseSafely(SseEmitter sseEmitter) {
        try {
            sseEmitter.complete();
        } catch (Exception e) {
            log.warn("SSE关闭失败（可能已完成）: {}", e.getMessage());
        }
    }
}
