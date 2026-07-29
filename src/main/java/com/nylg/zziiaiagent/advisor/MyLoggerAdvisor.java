package com.nylg.zziiaiagent.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.MessageType;
import reactor.core.publisher.Flux;

/**
 * 自定义日志记录 Advisor，用于在 AI 对话请求和响应前后打印日志。
 */
@Slf4j
public class MyLoggerAdvisor implements CallAdvisor, StreamAdvisor {

    /**
     * 同步调用增强：记录请求信息，执行后续链调用，再记录响应信息。
     *
     * @param chatClientRequest  当前请求对象，包含提示词等信息
     * @param callAdvisorChain   调用链，用于继续执行后续 Advisor 和目标方法
     * @return 经过链处理后返回的响应对象
     */
    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        // 记录请求日志（消息统计 + 用户问题）
        this.logRequest(chatClientRequest);

        // 继续执行调用链（可能包含其他 Advisor 以及实际 AI 调用）
        ChatClientResponse chatClientResponse = callAdvisorChain.nextCall(chatClientRequest);

        // 记录响应日志（AI 返回的文本内容）
        this.logResponse(chatClientResponse);

        return chatClientResponse;
    }

    /**
     * 流式调用增强：记录请求信息，执行后续链调用，并将流式响应聚合后统一记录响应日志。
     * @param chatClientRequest   当前请求对象
     * @param streamAdvisorChain  流式调用链
     * @return 包含聚合后完整响应的 Flux 流
     */
    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest,
                                                 StreamAdvisorChain streamAdvisorChain) {
        // 记录请求日志
        this.logRequest(chatClientRequest);

        // 获取下游链返回的流式响应 Flux
        Flux<ChatClientResponse> chatClientResponses = streamAdvisorChain.nextStream(chatClientRequest);

        // 聚合流式响应，并在聚合完成后执行 logResponse 方法记录最终响应
        return (new ChatClientMessageAggregator())
                .aggregateChatClientResponse(chatClientResponses, this::logResponse);
    }

    /**
     * 记录请求信息：打印总消息条数以及从中提取的用户问题（如果存在）。
     *
     * @param request 请求对象，包含消息指令列表
     */
    protected void logRequest(ChatClientRequest request) {
        // 获取所有消息指令（包括系统、用户、助手等）
        var instructions = request.prompt().getInstructions();
        int messageCount = instructions.size();

        // 从后往前遍历，找到最新的用户消息
        String originalQuestion = "";
        for (int i = instructions.size() - 1; i >= 0; i--) {
            var msg = instructions.get(i);
            if (msg.getMessageType() == MessageType.USER) {
                originalQuestion = msg.getText();
                break;
            }
        }

        // 根据是否找到用户问题，输出不同格式的日志
        if (!originalQuestion.isEmpty()) {
            log.info("AI request (共{}条消息), 用户问题: {}", messageCount, originalQuestion);
        } else {
            log.info("AI request (共{}条消息)", messageCount);
        }
    }

    /**
     * 记录响应信息：打印 AI 返回的完整文本内容。
     * @param chatClientResponse 包含 AI 响应的对象
     */
    protected void logResponse(ChatClientResponse chatClientResponse) {
        // 从响应结果中提取输出文本
        String responseText = chatClientResponse.chatResponse().getResult().getOutput().getText();
        log.info("AI response: {}", responseText);
    }

    /**
     * 返回该 Advisor 的名称，用于日志或调试。
     *
     * @return 类名（简单类名）
     */
    @Override
    public String getName() {
        return this.getClass().getSimpleName();
    }

    /**
     * 返回该 Advisor 的执行顺序（数值越小优先级越高）。
     * @return 顺序值 0
     */
    @Override
    public int getOrder() {
        return 0;
    }
}