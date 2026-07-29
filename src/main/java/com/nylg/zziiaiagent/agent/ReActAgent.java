package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.AgentState;
import com.nylg.zziiaiagent.agent.model.StepResult;
import lombok.extern.slf4j.Slf4j;

/**
 * ReAct (Reasoning and Acting) 模式的代理抽象类
 * 实现了思考-行动的循环模式
 */
@Slf4j
public abstract class ReActAgent extends BaseAgent {

    public abstract boolean think();

    public abstract String act();

    /**
     * 结构化单步执行，供流式编排器使用。
     */
    public StepResult executeStep() {
        try {
            boolean needAct = think();
            if (!needAct) {
                log.info("思考完成 - 无需行动");
                return StepResult.finalAnswer(null);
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

    @Override
    public String step() {
        return executeStep().getDisplayMessage();
    }
}
