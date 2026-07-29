package com.nylg.zziiaiagent.agent;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.nylg.zziiaiagent.agent.model.AgentState;
import com.nylg.zziiaiagent.agent.model.StepResult;
import com.nylg.zziiaiagent.agent.util.AskUserParser;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 处理工具调用的基础代理类，具体实现了 think 和 act 方法，可以用作创建实例的父类
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Slf4j
public class ToolCallAgent extends ReActAgent {

    //可用的工具
    private final ToolCallback[] availableTools;
    //工具调用管理者
    private final ToolCallingManager toolCallManager;
    // 保存工具调用信息的响应结果（要调用那些工具）
    private ChatResponse toolCallResponse;

    // 禁用 Spring AI 内置的工具调用机制，自己维护选项和消息上下文
    private final ChatOptions chatOptions;

    public ToolCallAgent(ToolCallback[] availableTools) {
        super();
        this.availableTools = availableTools;
        this.toolCallManager = ToolCallingManager.builder().build();
        // 禁用 Spring AI 内置的工具调用机制，自己维护选项和消息上下文
        this.chatOptions = DashScopeChatOptions.builder()
                .withInternalToolExecutionEnabled(false)
                .build();
    }

    /**
     * 处理当前状态并决定下一步行动
     *
     * @return 是否需要执行行动
     */
    @Override
    public boolean think() {
        // 1、将下一步提示词合并到系统提示词中（而非作为 UserMessage 暴露给模型）
        String effectiveSystemPrompt = getSystemPrompt();
        if (StrUtil.isNotBlank(getNextStepPrompt())) {
            effectiveSystemPrompt = effectiveSystemPrompt + "\n\n" + getNextStepPrompt();
        }
        try {
            // 2、调用 AI 大模型，获取工具调用结果
            List<Message> messageList = getMessageList();
            Prompt prompt = new Prompt(messageList, this.chatOptions);
            ChatResponse chatResponse = getChatClient().prompt(prompt)
                    .system(effectiveSystemPrompt)
                    .toolCallbacks(availableTools)
                    .call()
                    .chatResponse();
            // 记录响应，用于 Act
            this.toolCallResponse = chatResponse;
            // 3、解析工具调用结果，获取要调用的工具
            // 获取助手消息
            AssistantMessage assistantMessage = chatResponse.getResult().getOutput();
            // 获取要调用的工具列表
            List<AssistantMessage.ToolCall> toolCalls = assistantMessage.getToolCalls();

            // 打印每个工具的名称
            log.info("=== 工具列表 ===");
            for (int i = 0; i < toolCalls.size(); i++) {
                AssistantMessage.ToolCall toolCall = toolCalls.get(i);
                log.info("工具 {}: {}", i + 1, toolCall.name());
            }
            log.info("===============");
            // 输出提示信息
            String result = assistantMessage.getText();
            log.info(getName() + "的思考：" + result);
            log.info(getName() + "选择了 " + toolCalls.size() + " 个工具来使用");
            String toolCallInfo = toolCalls.stream()
                    .map(toolCall -> String.format("工具名称：%s，参数：%s", toolCall.name(), toolCall.arguments()))
                    .collect(Collectors.joining("\n"));
            log.info(toolCallInfo);
            // 如果不需要调用工具，返回 false
            if (toolCalls.isEmpty()) {
                // 只有不调用工具时，才需要手动记录助手消息
                getMessageList().add(assistantMessage);
                return false;
            } else {
                // 需要调用工具时，无需记录助手消息，因为调用工具时会自动记录
                log.info(getName() + "开始调用工具");
                return true;
            }
        } catch (Exception e) {
            log.error(getName() + "的思考过程遇到了问题：" + e.getMessage());
            getMessageList().add(new AssistantMessage("在思考过程中遇到了错误：" + e.getMessage()));
            return false;
        }

    }

    /**
     * 获取AI的思考内容
     * @return 思考内容
     */
    public String getThoughtContent() {
        if (toolCallResponse != null && toolCallResponse.getResult() != null) {
            AssistantMessage assistantMessage = toolCallResponse.getResult().getOutput();
            if (assistantMessage != null) {
                return assistantMessage.getText();
            }
        }
        return null;
    }

    /**
     *  执行工具调用并处理结果
      * @return
     */
    @Override
    public String act() {
        if (!toolCallResponse.hasToolCalls()) {
            return "没有工具需要调用";
        }
        // 调用工具
        Prompt prompt = new Prompt(getMessageList(), this.chatOptions);
        ToolExecutionResult toolExecutionResult = toolCallManager.executeToolCalls(prompt, toolCallResponse);
        // 记录消息上下文，conversationHistory 已经包含了助手消息和工具调用返回的结果
        setMessageList(toolExecutionResult.conversationHistory());
        ToolResponseMessage toolResponseMessage = (ToolResponseMessage) CollUtil.getLast(toolExecutionResult.conversationHistory());
        // 判断是否调用了终止工具
        boolean terminateToolCalled = toolResponseMessage.getResponses().stream()
                .anyMatch(response -> response.name().equals("doTerminate"));
        if (terminateToolCalled){
            log.info("任务结束");
            // 任务结束，更改状态
            setState(AgentState.FINISHED);
        }

        String results = toolResponseMessage.getResponses().stream()
                .map(response -> "工具" + response.name() + "的返回结果：" + response.responseData())
                .collect(Collectors.joining("\n"));
        log.info(getName() + "调用了工具的助手消息：" + results);
        return results;
    }

    @Override
    public StepResult executeStep() {
        try {
            boolean needAct = think();
            String thought = getThoughtContent();
            if (!needAct) {
                String question = AskUserParser.extractQuestion(thought);
                if (question != null) {
                    return StepResult.awaitingUser(thought, question);
                }
                return StepResult.finalAnswer(thought);
            }
            log.info("开始执行行动");
            String actResult = act();
            if (getState() == AgentState.FINISHED) {
                return StepResult.terminated(actResult);
            }
            return StepResult.toolExecuted(actResult);
        } catch (Exception e) {
            log.error("步骤执行失败", e);
            return StepResult.failed("步骤执行失败：" + e.getMessage());
        }
    }
}

