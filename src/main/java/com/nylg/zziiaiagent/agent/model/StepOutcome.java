package com.nylg.zziiaiagent.agent.model;

/**
 * 单步执行结果类型。
 */
public enum StepOutcome {

    /** 需要等待用户输入（含 [ASK_USER]） */
    AWAITING_USER,

    /** AI 给出最终回答，无需继续调用工具 */
    FINAL_ANSWER,

    /** 工具已执行 */
    TOOL_EXECUTED,

    /** 调用了 doTerminate 或 Agent 状态已结束 */
    TERMINATED,

    /** 步骤执行失败 */
    FAILED
}
