package com.nylg.zziiaiagent.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;

/**
 * 循环检测 Advisor
 * 用于检测智能体是否陷入重复响应的循环状态
 */
@Slf4j
public class LoopDetectionAdvisor implements CallAdvisor, StreamAdvisor {

    private final int repeatLimit = 2;

    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        this.logRequest(chatClientRequest);

        // 检查是否陷入循环
        if (isStuck(chatClientRequest)) {
            chatClientRequest = modifyRequestForStuckState(chatClientRequest);
        }

        ChatClientResponse chatClientResponse = callAdvisorChain.nextCall(chatClientRequest);
        this.logResponse(chatClientResponse);
        return chatClientResponse;
    }

    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        this.logRequest(chatClientRequest);

        // 检查是否陷入循环
        if (isStuck(chatClientRequest)) {
            chatClientRequest = modifyRequestForStuckState(chatClientRequest);
        }

        Flux<ChatClientResponse> chatClientResponses = streamAdvisorChain.nextStream(chatClientRequest);
        return (new ChatClientMessageAggregator()).aggregateChatClientResponse(chatClientResponses, this::logResponse);
    }


    /**
     * 修改请求以处理陷入循环的状态
     */
    protected ChatClientRequest modifyRequestForStuckState(ChatClientRequest request) {
        // 引导提示词
        String stuckPrompt = "【循环检测警告】系统检测到您正在重复相同的响应。请立即采取以下行动：" +
                "1) 停止当前重复的思路；" +
                "2) 回顾之前已尝试的方法；" +
                "3) 选择一个完全不同的解决路径或者使用其他可用工具；" +
                "4) 提供与之前不同的具体行动方案。";
        String currentSystemPrompt = request.prompt().
                getSystemMessage() != null ? request.prompt().getSystemMessage().getText() : "";
        log.info("当前系统提示词: {}", currentSystemPrompt);
        log.info("智能体检测到循环状态，已添加引导提示");
        // 创建新的系统提示词
        String newSystemPrompt=stuckPrompt+"\n\n"+currentSystemPrompt;
        log.info("新的系统提示词: {}", newSystemPrompt);
        //获取所有的信息
        List<Message> messages = request.prompt().getInstructions();
        // 创建新的消息列表
        List<Message> newMessages = new ArrayList<>(messages);
        // 移除旧的系统消息并添加新的
        newMessages.removeIf(message -> message instanceof SystemMessage);
        newMessages.add(0, new SystemMessage(newSystemPrompt));
        // 创建新的 Prompt 并返回修改后的请求
        Prompt newPrompt = new Prompt(newMessages, request.prompt().getOptions());
        log.info("修改后的 Prompt: {}", newPrompt);
        return request.mutate().prompt(newPrompt).build();
    }

    /**
     * 检查代理是否陷入循环
     *
     * @return 是否陷入循环
     */
    protected boolean isStuck(ChatClientRequest request) {
        // 获取所有消息
        List<Message> messages = request.prompt().getInstructions();
        // 检查消息数量
        if (messages.size() < 2) {
            return false;
        }
        // 获取最后一条助手消息
        Message lastMessage = null;
        int lastMessageIndex = -1;

        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof AssistantMessage) {
                lastMessage = messages.get(i);
                lastMessageIndex = i;
                break;
            }
        }
        // 检查最后一条助手消息
        if (lastMessage == null || lastMessage.getText() == null || lastMessage.getText().isEmpty()) {
            return false;
        }
        // 计算重复内容出现次数,从最后一条助手消息的索引开始遍历
        int count = 0;
        for (int i = lastMessageIndex - 1; i >= 0; i--) {
            Message message = messages.get(i);
            if (message instanceof AssistantMessage &&
                    lastMessage.getText().equals(message.getText())) {
                count++;
            }
        }
        // 返回结果
        boolean result = count >= repeatLimit;
        if (result) {
            log.warn("检测到 {} 次重复响应，阈值: {}", count, repeatLimit);
        }
        return result;
    }

    /**
     * 检查代理是否陷入循环（基于 Prompt 的辅助方法，用于测试）
     *
     * @param prompt 提示对象
     * @return 是否陷入循环
     */
    public boolean isStuckByPrompt(Prompt prompt) {
        List<Message> messages = prompt.getInstructions();

        if (messages.size() < 2) {
            return false;
        }

        // 获取最后一条助手消息
        Message lastMessage = null;
        int lastMessageIndex = -1;

        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof AssistantMessage) {
                lastMessage = messages.get(i);
                lastMessageIndex = i;
                break;
            }
        }

        if (lastMessage == null || lastMessage.getText() == null || lastMessage.getText().isEmpty()) {
            return false;
        }

        int count = 0;
        for (int i = lastMessageIndex - 1; i >= 0; i--) {
            Message message = messages.get(i);
            if (message instanceof AssistantMessage &&
                    lastMessage.getText().equals(message.getText())) {
                count++;
            }
        }

        boolean isStuck = count >= this.repeatLimit;
        if (isStuck) {
            log.warn("检测到 {} 次重复响应，阈值: {}", count, repeatLimit);
        }

        return isStuck;
    }

    /**
     * 处理陷入循环的状态（基于 Prompt 的辅助方法，用于测试）
     *
     * @param prompt 提示对象
     * @return 修改后的 Prompt
     */
    public Prompt handleStuckStateByPrompt(Prompt prompt) {
        String stuckPrompt = "检测到重复响应模式。请改变策略，避免重复已尝试过的无效路径。尝试使用不同的方法或工具来解决问题。";

        // 在系统提示中添加警告
        String currentSystemPrompt = prompt.getSystemMessage() != null
                ? prompt.getSystemMessage().getText()
                : "";

        String newSystemPrompt = stuckPrompt + "\n\n" + currentSystemPrompt;

        log.info("智能体检测到循环状态，已添加引导提示");


        // 创建新的消息列表，替换系统消息
        List<Message> originalMessages = prompt.getInstructions();
        log.info("当前系统提示: {}", currentSystemPrompt);
        List<Message> newMessages = new ArrayList<>(originalMessages);
        log.info("修改后的系统提示: {}", newSystemPrompt);

        // 移除旧的系统消息并添加新的
        newMessages.removeIf(msg -> msg instanceof SystemMessage);
        newMessages.add(0, new SystemMessage(newSystemPrompt));
        log.info("修改后的消息列表: {}", newMessages);
        log.info("修改后的 Prompt: {}", new Prompt(newMessages, prompt.getOptions()));

        return new Prompt(newMessages, prompt.getOptions());
    }

    protected void logRequest(ChatClientRequest request) {
        log.info("AI request messages count: {}", request.prompt().getInstructions().size());
    }

    protected void logResponse(ChatClientResponse chatClientResponse) {
        log.info("AI response: {}", chatClientResponse.chatResponse().getResult().getOutput().getText());
    }

    public String getName() {
        return this.getClass().getSimpleName();
    }

    public int getOrder() {
        return 1; // 设置在 MyLoggerAdvisor 之后执行
    }
}
