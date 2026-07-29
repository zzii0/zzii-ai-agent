package com.nylg.zziiaiagent.advisor;

import com.nylg.zziiaiagent.config.SecurityProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import reactor.core.publisher.Flux;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 内容过滤顾问
 */
@Slf4j
public class ContentFilterAdvisor implements CallAdvisor, StreamAdvisor {


    /**
     * 安全配置属性
     */
    private final SecurityProperties securityProperties;

    /**
     * 默认的违禁词列表
     */
    private static final List<String> DEFAULT_PROHIBITED_WORDS = loadProhibitedWords();

    /**
     * 加载违禁词列表
     * @return 违禁词列表
     */
    private static List<String> loadProhibitedWords() {
        List<String> words = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        Objects.requireNonNull(ContentFilterAdvisor.class.getClassLoader()
                                .getResourceAsStream("document/prohibited-words.txt")),
                        StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty()) {
                    words.addAll(Arrays.asList(line.split(",")));
                }
            }
            log.info("成功加载违禁词库，共{}个违禁词", words.size());
        } catch (Exception e) {
            log.error("加载违禁词库失败", e);
        }
        return words;
    }

    public ContentFilterAdvisor(SecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    /**
     * 同步调用拦截
     * @param chatClientRequest 聊天客户端请求
     * @param callAdvisorChain 调用顾问链
     * @return 聊天客户端响应
     */
    @Override
    public ChatClientResponse adviseCall(ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {
        String userText = extractUserText(chatClientRequest);
        if (userText != null && containsProhibitedWords(userText)) {
            log.warn("违禁词校验拦截（同步调用）: {}", userText);
            return buildRejectionResponse(chatClientRequest);
        }
        return callAdvisorChain.nextCall(chatClientRequest);
    }

    /**
     * 流式调用拦截
     * @param chatClientRequest 聊天客户端请求
     * @param streamAdvisorChain 流顾问链
     * @return 聊天客户端响应流
     */
    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest chatClientRequest, StreamAdvisorChain streamAdvisorChain) {
        String userText = extractUserText(chatClientRequest);
        if (userText != null && containsProhibitedWords(userText)) {
            log.warn("违禁词校验拦截（流式调用）: {}", userText);
            return Flux.just(buildRejectionResponse(chatClientRequest));
        }
        return streamAdvisorChain.nextStream(chatClientRequest);
    }

    /**
     * 从聊天请求中提取用户消息
     * @param request 聊天请求
     * @return 用户消息
     */
    private String extractUserText(ChatClientRequest request) {
        var instructions = request.prompt().getInstructions();
        // 从后往前遍历，找到最新的用户消息
        for (int i = instructions.size() - 1; i >= 0; i--) {
            var msg = instructions.get(i);
            if (msg.getMessageType() == MessageType.USER) {
                return msg.getText();
            }
        }
        return null;
    }

    /**
     * 检查输入是否包含违禁词
     * @param input 输入内容
     * @return 是否包含违禁词
     */
    private boolean containsProhibitedWords(String input) {
        if (input == null || input.trim().isEmpty()) {
            return false;
        }
        String lowerInput = input.toLowerCase();

        for (String word : DEFAULT_PROHIBITED_WORDS) {
            if (lowerInput.contains(word.toLowerCase())) {
                log.warn("检测到违禁词: {}", word);
                return true;
            }
        }

        String[] customWords = securityProperties.getContentFilter().getCustomWords();
        if (customWords != null) {
            for (String word : customWords) {
                if (lowerInput.contains(word.toLowerCase())) {
                    log.warn("检测到自定义违禁词: {}", word);
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * 构建拒绝响应
     * @param request 聊天请求
     * @return 聊天客户端响应
     */
    private ChatClientResponse buildRejectionResponse(ChatClientRequest request) {
        String rejectionText = "抱歉，您的消息包含不当内容，无法处理。请遵守相关法律法规，文明交流。";
        AssistantMessage assistantMessage = new AssistantMessage(rejectionText);
        Generation generation = new Generation(assistantMessage);
        ChatResponse chatResponse = new ChatResponse(List.of(generation));
        return ChatClientResponse.builder()
                .chatResponse(chatResponse)
                .build();
    }

    @Override
    public String getName() {
        return this.getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
