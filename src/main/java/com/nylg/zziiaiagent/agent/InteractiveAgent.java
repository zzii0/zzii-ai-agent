package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.AgentState;
import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 交互式智能体基类：支持 SSE 流式输出与 [ASK_USER] 用户交互。
 * 会话状态由 {@link AgentSessionManager} 统一管理。
 */
@Slf4j
public abstract class InteractiveAgent extends ToolCallAgent {

    private final Executor agentTaskExecutor;
    private final AgentSessionManager sessionManager;
    private final AtomicBoolean resourcesCleaned = new AtomicBoolean(false);

    public InteractiveAgent(ToolCallback[] availableTools,
                            Executor agentTaskExecutor,
                            AgentSessionManager sessionManager) {
        super(availableTools);
        this.agentTaskExecutor = agentTaskExecutor;
        this.sessionManager = sessionManager;
    }

    protected AgentSessionManager getSessionManager() {
        return sessionManager;
    }

    /**
     * 以流式方式执行智能体任务，并绑定到指定会话与用户。
     */
    public SseEmitter runStreamWithSession(String userPrompt, String sessionId, Long userId) {
        resourcesCleaned.set(false);
        SseEmitter sseEmitter = new SseEmitter(sessionManager.getSseTimeoutMs());

        sessionManager.registerEmitter(sessionId, sseEmitter, userId);
        setupEmitterCallbacks(sseEmitter, sessionId);

        CompletableFuture.runAsync(
                () -> executeStreamWithSession(userPrompt, sessionId, sseEmitter),
                agentTaskExecutor
        );

        return sseEmitter;
    }

    protected abstract void executeStreamWithSession(String userPrompt, String sessionId, SseEmitter sseEmitter);

    protected void setupEmitterCallbacks(SseEmitter sseEmitter, String sessionId) {
        sseEmitter.onTimeout(() -> {
            log.warn("SSE connection timeout, sessionId={}", sessionId);
            sessionManager.markCancelled(sessionId);
            this.setState(AgentState.ERROR);
            cleanupSessionResources(sessionId);
        });

        sseEmitter.onCompletion(() -> {
            if (this.getState() == AgentState.RUNNING) {
                this.setState(AgentState.FINISHED);
            }
            cleanupSessionResources(sessionId);
            log.info("SSE connection completed, sessionId={}", sessionId);
        });

        sseEmitter.onError(ex -> {
            log.warn("SSE connection error, sessionId={}: {}", sessionId, ex.getMessage());
            sessionManager.markCancelled(sessionId);
            if (this.getState() == AgentState.RUNNING) {
                this.setState(AgentState.ERROR);
            }
            cleanupSessionResources(sessionId);
        });
    }

    /**
     * 幂等清理会话资源，可在 finally / onCompletion / onTimeout 中安全重复调用。
     */
    public void cleanupSessionResources(String sessionId) {
        if (!resourcesCleaned.compareAndSet(false, true)) {
            return;
        }
        sessionManager.removePendingAnswer(sessionId);
        sessionManager.unregisterEmitter(sessionId);
        this.cleanup();
    }

    @Override
    public void cleanup() {
        super.cleanup();
    }
}
