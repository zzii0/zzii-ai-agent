package com.nylg.zziiaiagent.agent.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SseEventTypeTest {

    @Test
    void formatsPrefixedEvents() {
        assertEquals("[SESSION_ID]abc", SseEventType.SESSION_ID.format("abc"));
        assertEquals("[THOUGHT]思考", SseEventType.THOUGHT.format("思考"));
        assertEquals("[WAITING_FOR_USER]预算？", SseEventType.WAITING_FOR_USER.format("预算？"));
        assertEquals("[USER_ANSWER_RECEIVED]100", SseEventType.USER_ANSWER_RECEIVED.format("100"));
        assertEquals("[STOPPED]用户已停止生成", SseEventType.STOPPED.stoppedMessage());
    }

    @Test
    void formatsStandaloneEvents() {
        assertEquals("[DONE]", SseEventType.DONE.format(null));
        assertEquals("[USER_ANSWER_TIMEOUT]", SseEventType.USER_ANSWER_TIMEOUT.format("ignored"));
        assertEquals("Step 1: ok", SseEventType.STEP.format("Step 1: ok"));
    }
}
