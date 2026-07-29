package com.nylg.zziiaiagent.agent.model;

/**
 * Manus SSE 事件类型，前缀与前端 SuperAgent.vue 约定保持一致。
 */
public enum SseEventType {

    SESSION_ID("[SESSION_ID]"),
    THOUGHT("[THOUGHT]"),
    WAITING_FOR_USER("[WAITING_FOR_USER]"),
    USER_ANSWER_RECEIVED("[USER_ANSWER_RECEIVED]"),
    USER_ANSWER_TIMEOUT("[USER_ANSWER_TIMEOUT]"),
    DONE("[DONE]"),
    STOPPED("[STOPPED]"),
    STEP(null);

    private final String prefix;

    SseEventType(String prefix) {
        this.prefix = prefix;
    }

    /**
     * 将事件格式化为 SSE 数据字符串。
     */
    public String format(String payload) {
        if (this == STEP) {
            return payload;
        }
        if (this == USER_ANSWER_TIMEOUT || this == DONE) {
            return prefix;
        }
        return prefix + (payload != null ? payload : "");
    }

    public String stoppedMessage() {
        return format("用户已停止生成");
    }
}
