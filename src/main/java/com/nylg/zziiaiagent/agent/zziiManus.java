package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.AgentState;
import com.nylg.zziiaiagent.agent.prompt.ManusPromptProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * zziiManus 是一个全能AI助手代理实现，继承自 {@link InteractiveAgent}。
 * 它能够根据用户需求智能选择是否调用工具（本地或MCP工具），
 * 支持多轮对话、交互式询问（ASK_USER）、流式响应（SSE）以及循环检测。
 * 该类为原型作用域（Prototype），每次请求都创建独立实例，确保会话隔离。
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)  // 每次请求创建一个新实例
@Slf4j
public class zziiManus extends InteractiveAgent {

    /**
     * 构造方法，注入共享的工具数组和ChatClient。
     * 初始化时设置Agent名称、系统提示词、下一步执行提示词、最大步数等核心配置。
     *
     * @param sharedTools        合并后的所有工具回调（本地+MCP）
     * @param sharedChatClient   共享的ChatClient实例（带有默认Advisor）
     * @param manusPromptProvider 从外部文件加载的系统提示词与下一步提示词
     */
    public zziiManus(ToolCallback[] sharedTools,
                     ChatClient sharedChatClient,
                     ManusPromptProvider manusPromptProvider) {
        super(sharedTools);
        this.setName("zziiManus");
        this.setSystemPrompt(manusPromptProvider.getSystemPrompt());
        this.setNextStepPrompt(manusPromptProvider.getNextStepPrompt());
        this.setMaxSteps(20);  // 最大执行步数，防止无限循环

        this.setChatClient(sharedChatClient);

        log.info("zziiManus 实例创建完成（原型作用域，会话隔离）");
    }

    /**
     * 核心执行方法，通过SSE流式处理用户请求。
     * 该方法会循环执行步骤，每一步可能调用工具、生成思考内容或询问用户。
     *
     * @param userPrompt 用户输入的提示词
     * @param sessionId  当前会话ID，用于关联SSE和状态
     * @param sseEmitter 用于推送流式消息的SSE发射器
     */
    @Override
    protected void executeStreamWithSession(String userPrompt, String sessionId, SseEmitter sseEmitter) {
        // ==================== 1. 初始校验与状态检查 ====================
        try {
            // 检查智能体状态是否为空闲，非空闲状态下不允许重新运行
            if (this.getState() != AgentState.IDLE) {
                sseEmitter.send("错误：无法根据当前状态运行代理：" + this.getState());
                sseEmitter.complete();
                return;
            }
            // 检查用户提示词是否为空（或仅包含空白字符）
            if (userPrompt == null || userPrompt.trim().isEmpty()) {
                sseEmitter.send("错误：无法使用空的提示词运行代理");
                sseEmitter.complete();
                return;
            }
        } catch (Exception e) {
            // 如果发送错误消息时发生异常，直接以错误结束发射器
            sseEmitter.completeWithError(e);
        }

        // ==================== 2. 初始化运行状态 ====================
        this.setState(AgentState.RUNNING);          // 切换为运行中状态
        getMessageList().add(new UserMessage(userPrompt)); // 将用户输入加入消息历史

        try {
            // 发送会话ID给前端，便于前端识别当前会话
            sseEmitter.send("[SESSION_ID]" + sessionId);

            // ==================== 3. 主循环：逐步执行智能体 ====================
            boolean isDoneSent = false;  // 标记是否已发送 [DONE]
            for (int i = 0; i < getMaxSteps() && getState() != AgentState.FINISHED; i++) {
                // 3.1 检测是否收到停止信号（会话被移除表示用户要求停止）
                if (!activeEmitters.containsKey(sessionId)) {
                    log.info("检测到停止信号，终止执行: {}", sessionId);
                    try {
                        sseEmitter.send("[STOPPED]用户已停止生成");
                    } catch (Exception e) {
                        log.warn("SSE已关闭，无法发送停止消息: {}", e.getMessage());
                    }
                    try {
                        sseEmitter.complete();
                    } catch (Exception e) {
                        log.warn("SSE已完成，无需重复关闭: {}", e.getMessage());
                    }
                    return; // 直接结束方法
                }

                // 3.2 记录当前步骤编号
                int stepNumber = i + 1;
                setCurrentStep(stepNumber);
                log.info("Executing step {}/{}", stepNumber, getMaxSteps());

                // 执行单步操作（调用父类的 step() 方法，包含思考、工具调用等）
                String stepResult = step();

                // 再次检查停止信号（可能在 step() 执行期间被触发）
                if (!activeEmitters.containsKey(sessionId)) {
                    log.info("检测到停止信号，终止执行: {}", sessionId);
                    break;
                }

                // 3.3 提取并发送思考内容（如果有）
                String thoughtContent = getThoughtContent();
                if (thoughtContent != null && !thoughtContent.trim().isEmpty()) {
                    try {
                        sseEmitter.send("[THOUGHT]" + thoughtContent);
                        log.info("发送思考内容到前端: {}", thoughtContent);
                    } catch (Exception e) {
                        log.warn("发送思考内容失败，可能已停止: {}", e.getMessage());
                        break; // 发送失败则退出循环
                    }
                }

                // 3.4 处理可能包含用户提问的响应
                Message lastMessage = getMessageList().get(getMessageList().size() - 1);
                if (lastMessage instanceof AssistantMessage assistantMessage) {
                    String content = assistantMessage.getText();
                    String question = extractQuestion(content); // 检测是否包含 [ASK_USER] 标记

                    if (question != null) {
                        // 3.4.1 创建待回答的会话对象，并放入全局映射
                        UserAnswer userAnswer = createPendingQuestion(sessionId);

                        // 发送等待用户输入的消息给前端（前端据此展示输入框）
                        try {
                            String askMessage = "[WAITING_FOR_USER]" + question;
                            sseEmitter.send(askMessage);
                        } catch (Exception e) {
                            log.warn("发送等待用户消息失败，可能已停止: {}", e.getMessage());
                            break;
                        }

                        log.info("等待用户回答: {}", question);

                        // 3.4.2 阻塞等待用户回答（超时时间300秒）
                        String answer = userAnswer.waitForAnswer(300000);

                        // 等待期间也可能触发停止信号，再次检查
                        if (!activeEmitters.containsKey(sessionId)) {
                            log.info("检测到停止信号，终止执行: {}", sessionId);
                            break;
                        }

                        // 3.4.3 处理用户回答（正常回答或超时）
                        if (answer != null && !answer.isEmpty()) {
                            // 有回答：构造反馈消息加入历史，移除待回答记录，通知前端收到回答
                            String feedbackMessage = String.format("[用户反馈] %s\n用户回答: %s", question, answer);
                            getMessageList().add(new UserMessage(feedbackMessage));
                            removePendingAnswer(sessionId);

                            try {
                                sseEmitter.send("[USER_ANSWER_RECEIVED]" + answer);
                                log.info("收到用户回答，继续执行: {}", answer);
                            } catch (Exception e) {
                                log.warn("发送用户回答确认失败，可能已停止: {}", e.getMessage());
                                break;
                            }
                        } else {
                            // 超时或无回答：构造超时消息加入历史，移除记录，通知前端超时
                            String feedbackMessage = String.format("[用户反馈] %s\n用户回答: 用户超时未回答", question);
                            getMessageList().add(new UserMessage(feedbackMessage));
                            removePendingAnswer(sessionId);

                            try {
                                sseEmitter.send("[USER_ANSWER_TIMEOUT]");
                                log.info("用户回答超时，继续执行");
                            } catch (Exception e) {
                                log.warn("发送超时消息失败，可能已停止: {}", e.getMessage());
                                break;
                            }
                        }

                        continue; // 处理完用户交互后，继续下一次循环（重新思考）
                    }
                }

                // 3.5 如果没有 [ASK_USER]，检查是否是最终回答（无需行动且无工具调用）
                // 如果 stepResult 包含"无需行动"，说明 AI 已给出最终答案，结束循环
                if (stepResult != null && stepResult.contains("无需行动")) {
                    log.info("AI已给出最终答案，结束循环");
                    try {
                        sseEmitter.send("[DONE]");
                        sseEmitter.complete();
                        isDoneSent = true;
                    } catch (Exception e) {
                        log.warn("发送完成消息或关闭SSE失败: {}", e.getMessage());
                    }
                    setState(AgentState.FINISHED);
                    break;
                }

                // 3.6 发送当前步骤的执行结果（工具调用结果等）
                if (!activeEmitters.containsKey(sessionId)) {
                    log.info("检测到停止信号，终止执行: {}", sessionId);
                    break;
                }

                try {
                    sseEmitter.send("Step " + (i + 1) + ": " + stepResult);
                } catch (Exception e) {
                    log.warn("发送步骤结果失败，可能已停止: {}", e.getMessage());
                    break;
                }
            }

            // ==================== 4. 循环结束后的收尾处理 ====================
            // 如果是因为达到最大步数而结束，标记完成
            if (getCurrentStep() >= getMaxSteps()) {
                setState(AgentState.FINISHED);
                try {
                    sseEmitter.send("执行结束：达到最大步骤（" + getMaxSteps() + "）");
                } catch (Exception e) {
                    log.warn("发送结束消息失败: {}", e.getMessage());
                }
            }

            // 发送最终完成标记并关闭连接
            if (!isDoneSent) {
                try {
                    sseEmitter.send("[DONE]");
                    sseEmitter.complete();
                } catch (Exception e) {
                    log.warn("发送完成消息或关闭SSE失败: {}", e.getMessage());
                }
            }

        } catch (Exception e) {
            // ==================== 异常处理 ====================
            setState(AgentState.ERROR);
            log.error("执行代理错误", e);
            try {
                sseEmitter.send("执行代理错误：" + e.getMessage());
                sseEmitter.complete();
            } catch (Exception ex) {
                sseEmitter.completeWithError(ex);
            }
        } finally {
            // ==================== 资源清理 ====================
            // 无论正常结束、异常还是被停止，都要注销发射器并清理资源
            unregisterEmitter(sessionId);
            this.cleanup();
        }
    }

}