package com.nylg.zziiaiagent.agent.model;

import lombok.Getter;

/**
 * 结构化单步执行结果，替代对中文字符串的 fragile 匹配。
 */
@Getter
public class StepResult {

    private final StepOutcome outcome;
    private final String message;
    private final String thoughtContent;
    private final String userQuestion;

    private StepResult(StepOutcome outcome, String message, String thoughtContent, String userQuestion) {
        this.outcome = outcome;
        this.message = message;
        this.thoughtContent = thoughtContent;
        this.userQuestion = userQuestion;
    }

    public static StepResult awaitingUser(String thoughtContent, String userQuestion) {
        return new StepResult(StepOutcome.AWAITING_USER, "等待用户回答", thoughtContent, userQuestion);
    }

    public static StepResult finalAnswer(String thoughtContent) {
        return new StepResult(StepOutcome.FINAL_ANSWER, "思考完成 - 无需行动", thoughtContent, null);
    }

    public static StepResult toolExecuted(String message) {
        return new StepResult(StepOutcome.TOOL_EXECUTED, message, null, null);
    }

    public static StepResult terminated(String message) {
        return new StepResult(StepOutcome.TERMINATED, message, null, null);
    }

    public static StepResult failed(String message) {
        return new StepResult(StepOutcome.FAILED, message, null, null);
    }

    public boolean isAwaitingUser() {
        return outcome == StepOutcome.AWAITING_USER;
    }

    public boolean isFinalAnswer() {
        return outcome == StepOutcome.FINAL_ANSWER;
    }

    public boolean isTerminated() {
        return outcome == StepOutcome.TERMINATED;
    }

    public boolean isFailed() {
        return outcome == StepOutcome.FAILED;
    }

    public boolean hasThought() {
        return thoughtContent != null && !thoughtContent.isBlank();
    }

    /** 供 {@link com.nylg.zziiaiagent.agent.BaseAgent#step()} 等旧接口兼容使用 */
    public String getDisplayMessage() {
        return message;
    }
}
