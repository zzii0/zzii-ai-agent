package com.nylg.zziiaiagent.agent;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase-1 会话停止 / 用户回答同步机制单元测试（不依赖 Spring 容器）。
 */
class InteractiveAgentSessionTest {

    @Test
    void stopChat_wakesWaitingThread() throws Exception {
        String sessionId = "test-stop-" + System.nanoTime();
        InteractiveAgent.UserAnswer pending = InteractiveAgent.createPendingQuestion(sessionId);

        AtomicReference<String> result = new AtomicReference<>("UNSET");
        CountDownLatch waiting = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);

        Thread waiter = new Thread(() -> {
            waiting.countDown();
            result.set(pending.waitForAnswer(30_000));
            done.countDown();
        });
        waiter.start();

        assertTrue(waiting.await(3, TimeUnit.SECONDS));
        // 稍等确保进入 wait
        Thread.sleep(50);

        assertTrue(InteractiveAgent.stopChat(sessionId));
        assertTrue(done.await(3, TimeUnit.SECONDS));
        assertNull(result.get());
        assertTrue(pending.isCancelled());
        assertNull(InteractiveAgent.getPendingAnswer(sessionId));
    }

    @Test
    void submitAnswer_rejectsAfterCancel() {
        String sessionId = "test-reject-" + System.nanoTime();
        InteractiveAgent.createPendingQuestion(sessionId);
        assertTrue(InteractiveAgent.stopChat(sessionId));
        assertFalse(InteractiveAgent.submitAnswer(sessionId, "too late"));
    }

    @Test
    void submitAnswer_succeedsOnce() {
        String sessionId = "test-once-" + System.nanoTime();
        InteractiveAgent.createPendingQuestion(sessionId);
        assertTrue(InteractiveAgent.submitAnswer(sessionId, "yes"));
        assertFalse(InteractiveAgent.submitAnswer(sessionId, "again"));
        InteractiveAgent.removePendingAnswer(sessionId);
    }
}
