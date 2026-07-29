package com.nylg.zziiaiagent.agent;

import cn.hutool.core.util.StrUtil;
import com.nylg.zziiaiagent.agent.model.AgentState;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 抽象基础代理类，用于管理代理状态和执行流程。
 * 提供状态转换、内存管理和基于步骤的执行循环的基础功能。
 * 子类必须实现step方法。
 */
@Data
@Slf4j
public abstract class BaseAgent {

    //核心属性
    private String name;

    //提示词
    private String systemPrompt;
    private String nextStepPrompt;

    //代理状态
    private AgentState state = AgentState.IDLE;

    //执行步骤控制
    private int currentStep = 0;
    private int maxSteps = 10;

    //LLM模型
    private ChatClient chatClient;

    // Memory 记忆（需要自主维护会话上下文）
    private List<Message> messageList = new ArrayList<>();


    /**
     * 运行代理
     * @param userPrompt 用户提示词
     * @return 代理执行结果
     */
    public String run(String userPrompt) {
        //基础校验
        if (this.state != AgentState.IDLE) {
            //无法根据当前状态运行智能体
            throw new RuntimeException("Cannot run agent from state: " + this.state);
        }
        if (StrUtil.isBlank(userPrompt)) {
            //无法使用空的用户提示（user prompt）来运行智能体
            throw new RuntimeException("Cannot run agent with empty user prompt");
        }
        //执行，状态变更
        this.state = AgentState.RUNNING;
        //记录上下文信息
        messageList.add(new UserMessage(userPrompt));
        //结果列表
        List<String> resultList = new ArrayList<>();
        try {
            //执行循环
            for (int i = 0; i < maxSteps && state != AgentState.FINISHED; i++) {
                int stepNumber = i + 1;
                currentStep = stepNumber;
                log.info("Executing step {}/{}", stepNumber, maxSteps);
                String stepResult = step();
                String result = "Step " + stepNumber + ": " + stepResult;
                resultList.add(result);
            }

            //检查是否超出步骤限制
            if (currentStep >= maxSteps) {
                this.state = AgentState.FINISHED;
                //终止：已达到最大步数
                resultList.add("Terminated: Reached max steps (" + maxSteps + ")");
            }
            return String.join("\n", resultList);
        } catch (Exception e) {
            this.state = AgentState.ERROR;
            log.error("error executing agent", e);
            return "执行错误: " + e.getMessage();
        } finally {
            //清理资源
            this.cleanup();
        }

    }

    /**
     * 定义单个步骤的执行逻辑
     * @return
     */
    public abstract String step();

    /**
     * 清理资源
     */
    public void cleanup() {

    }


}
