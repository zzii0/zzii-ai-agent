package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import com.nylg.zziiaiagent.agent.session.UserAnswer;
import com.nylg.zziiaiagent.config.AgentSessionProperties;
import com.nylg.zziiaiagent.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AgentSessionManager 单元测试（不依赖 Spring 容器）。
 */
class AgentSessionManagerTest {

    private AgentSessionManager sessionManager;

    @BeforeEach
    void setUp() {
        sessionManager = new AgentSessionManager(new AgentSessionProperties());
    }

    @Test
    void stopChat_wakesWaitingThread() throws Exception {
        String sessionId = "test-stop-" + System.nanoTime();
        UserAnswer pending = sessionManager.createPendingQuestion(sessionId);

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
        Thread.sleep(50);

        assertTrue(sessionManager.stopChat(sessionId));
        assertTrue(done.await(3, TimeUnit.SECONDS));
        assertNull(result.get());
        assertTrue(pending.isCancelled());
        assertNull(sessionManager.getPendingAnswer(sessionId));
    }

    @Test
    void submitAnswer_rejectsAfterCancel() {
        String sessionId = "test-reject-" + System.nanoTime();
        sessionManager.createPendingQuestion(sessionId);
        assertTrue(sessionManager.stopChat(sessionId));
        assertFalse(sessionManager.submitAnswer(sessionId, "too late"));
    }

    @Test
    void submitAnswer_succeedsOnce() {
        String sessionId = "test-once-" + System.nanoTime();
        sessionManager.createPendingQuestion(sessionId);
        assertTrue(sessionManager.submitAnswer(sessionId, "yes"));
        assertFalse(sessionManager.submitAnswer(sessionId, "again"));
        sessionManager.removePendingAnswer(sessionId);
    }

    @Test
    void cleanupExpiredCancelled_removesOldMarkers() {
        AgentSessionProperties props = new AgentSessionProperties();
        props.setCancelledTtlMs(1);
        AgentSessionManager manager = new AgentSessionManager(props);

        String sessionId = "test-ttl-" + System.nanoTime();
        manager.markCancelled(sessionId);
        assertTrue(manager.isCancelled(sessionId));
        assertEquals(1, manager.getCancelledSessionCount());

        try {
            Thread.sleep(5);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        manager.cleanupExpiredCancelled();
        assertFalse(manager.isCancelled(sessionId));
        assertEquals(0, manager.getCancelledSessionCount());
    }

    @Test
    void registerEmitter_clearsCancelledFlag() {
        String sessionId = "test-reregister-" + System.nanoTime();
        sessionManager.markCancelled(sessionId);
        assertTrue(sessionManager.isCancelled(sessionId));

        sessionManager.registerEmitter(sessionId, new SseEmitter(1000L), 1L);
        assertFalse(sessionManager.isCancelled(sessionId));
        assertEquals(1, sessionManager.getActiveEmitterCount());
        sessionManager.unregisterEmitter(sessionId);
    }

    @Test
    void assertSessionOwner_rejectsOtherUser() {
        String sessionId = "test-owner-" + System.nanoTime();
        sessionManager.registerEmitter(sessionId, new SseEmitter(1000L), 10L);
        assertThrows(BusinessException.class, () -> sessionManager.assertSessionOwner(sessionId, 99L));
        sessionManager.assertSessionOwner(sessionId, 10L);
        sessionManager.unregisterEmitter(sessionId);
    }

    @Test
    void ensureCanOwn_blocksActiveForeignSession() {
        String sessionId = "test-ensure-" + System.nanoTime();
        sessionManager.registerEmitter(sessionId, new SseEmitter(1000L), 10L);
        assertThrows(BusinessException.class, () -> sessionManager.ensureCanOwn(sessionId, 20L));
        sessionManager.ensureCanOwn(sessionId, 10L);
        sessionManager.unregisterEmitter(sessionId);
    }

    @Test
    void registerEmitter_replacesPreviousEmitter() {
        String sessionId = "test-replace-" + System.nanoTime();
        SseEmitter first = new SseEmitter(1000L);
        SseEmitter second = new SseEmitter(1000L);
        sessionManager.registerEmitter(sessionId, first, 1L);
        sessionManager.registerEmitter(sessionId, second, 1L);
        assertEquals(1, sessionManager.getActiveEmitterCount());
        sessionManager.unregisterEmitter(sessionId);
        assertEquals(0, sessionManager.getActiveEmitterCount());
    }
}
