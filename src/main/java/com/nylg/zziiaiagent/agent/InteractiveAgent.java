package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.AgentState;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 交互式智能体基类
 * 提供用户交互能力，支持在任务执行过程中向用户提问并等待回答。
 * 采用异步会话机制，适用于 Web 应用的 SSE 流式输出场景。
 * 核心功能：
 * - 在 AI 响应中嵌入 [ASK_USER] 标记，表示需要用户输入。
 * - 挂起当前执行线程，等待用户通过 API 提交回答后继续。
 * - 管理 SSE 连接的生命周期，支持流式输出和手动停止。
 */
@Slf4j
public abstract class InteractiveAgent extends ToolCallAgent {

    /** SSE 超时时间（毫秒） */
    public static final long SSE_TIMEOUT_MS = 300_000L;

    /** 等待用户回答超时时间（毫秒） */
    public static final long USER_ANSWER_TIMEOUT_MS = 300_000L;

    /**
     * 用户提问标记，AI 响应中包含此标记表示需要用户输入。
     * 格式：固定前缀 "[ASK_USER]" + 问题内容（后续部分）。
     */
    private static final String ASK_USER_MARKER = "[ASK_USER]";

    /**
     * 待回答问题的会话映射表
     * Key: sessionId，Value: UserAnswer
     */
    private static final Map<String, UserAnswer> pendingAnswers = new ConcurrentHashMap<>();

    /**
     * 活跃的 SSE 发射器映射表
     * Key: sessionId，Value: SseEmitter
     */
    protected static final Map<String, SseEmitter> activeEmitters = new ConcurrentHashMap<>();

    /**
     * 已被主动取消（停止/超时）的会话集合。
     * 与 emitter 生命周期解耦，保证 stop 信号在 wait 阻塞期间也能被检测到。
     */
    private static final Set<String> cancelledSessions = ConcurrentHashMap.newKeySet();

    /** Agent 异步执行线程池，避免占用 ForkJoinPool.commonPool */
    private final Executor agentTaskExecutor;

    /** 防止 cleanup / onCompletion / finally 重复清理 */
    private final AtomicBoolean resourcesCleaned = new AtomicBoolean(false);

    /**
     * 用户回答封装类
     * 提供同步等待和异步通知机制；支持主动取消以配合 stopChat。
     */
    public static class UserAnswer {
        private String answer;
        private volatile boolean answered;
        private volatile boolean cancelled;

        public UserAnswer() {
            this.answered = false;
            this.cancelled = false;
        }

        /**
         * 阻塞等待用户回答，直到收到回答、被取消或超时。
         *
         * @param timeoutMs 超时时间（毫秒）
         * @return 用户回答；超时、取消或中断时返回 null
         */
        public synchronized String waitForAnswer(long timeoutMs) {
            long startTime = System.currentTimeMillis();
            while (!answered && !cancelled) {
                try {
                    long remaining = timeoutMs - (System.currentTimeMillis() - startTime);
                    if (remaining <= 0) {
                        return null;
                    }
                    wait(remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            if (cancelled) {
                return null;
            }
            return answer;
        }

        /**
         * 设置用户回答并通知等待线程。
         * 若已回答或已取消，则忽略重复提交。
         *
         * @param answer 用户输入
         * @return true 表示成功提交，false 表示已结束（已回答或已取消）
         */
        public synchronized boolean setAnswer(String answer) {
            if (answered || cancelled) {
                return false;
            }
            this.answer = answer;
            this.answered = true;
            notifyAll();
            return true;
        }

        /**
         * 取消等待并唤醒阻塞线程（用于 stop / 会话清理）。
         */
        public synchronized void cancel() {
            if (answered || cancelled) {
                return;
            }
            this.cancelled = true;
            notifyAll();
        }

        public boolean isCancelled() {
            return cancelled;
        }

        public boolean isAnswered() {
            return answered;
        }
    }

    public InteractiveAgent(ToolCallback[] availableTools, Executor agentTaskExecutor) {
        super(availableTools);
        this.agentTaskExecutor = agentTaskExecutor;
    }

    /**
     * 从 AI 响应文本中提取需要用户回答的问题。
     *
     * @param aiResponse AI 生成的响应文本
     * @return 提取的问题字符串，若没有标记则返回 null
     */
    public static String extractQuestion(String aiResponse) {
        if (aiResponse == null || !aiResponse.contains(ASK_USER_MARKER)) {
            return null;
        }
        int markerIndex = aiResponse.indexOf(ASK_USER_MARKER);
        return aiResponse.substring(markerIndex + ASK_USER_MARKER.length()).trim();
    }

    /**
     * 为指定会话创建待回答对象。
     */
    public static UserAnswer createPendingQuestion(String sessionId) {
        UserAnswer userAnswer = new UserAnswer();
        pendingAnswers.put(sessionId, userAnswer);
        return userAnswer;
    }

    /**
     * 提交用户回答；若会话不存在、已取消或已回答则返回 false。
     */
    public static boolean submitAnswer(String sessionId, String answer) {
        if (isCancelled(sessionId)) {
            return false;
        }
        UserAnswer userAnswer = pendingAnswers.get(sessionId);
        if (userAnswer == null) {
            return false;
        }
        return userAnswer.setAnswer(answer);
    }

    public static UserAnswer getPendingAnswer(String sessionId) {
        return pendingAnswers.get(sessionId);
    }

    /**
     * 移除待回答记录；若仍在等待则取消以唤醒阻塞线程。
     */
    public static void removePendingAnswer(String sessionId) {
        UserAnswer removed = pendingAnswers.remove(sessionId);
        if (removed != null) {
            removed.cancel();
        }
    }

    /**
     * 会话是否已被停止或超时取消。
     */
    public static boolean isCancelled(String sessionId) {
        return cancelledSessions.contains(sessionId);
    }

    /**
     * 是否应终止执行：已取消，或 emitter 已从活跃表移除。
     */
    protected static boolean shouldStop(String sessionId) {
        return isCancelled(sessionId) || !activeEmitters.containsKey(sessionId);
    }

    public static void registerEmitter(String sessionId, SseEmitter emitter) {
        cancelledSessions.remove(sessionId);
        activeEmitters.put(sessionId, emitter);
        log.info("注册SSE会话: {}", sessionId);
    }

    public static void unregisterEmitter(String sessionId) {
        SseEmitter removed = activeEmitters.remove(sessionId);
        if (removed != null) {
            log.info("注销SSE会话: {}", sessionId);
        }
    }

    /**
     * 主动停止指定会话：标记取消、唤醒等待用户回答的线程、推送停止事件并关闭 SSE。
     *
     * @return true 表示找到并停止了活跃会话或待回答等待
     */
    public static boolean stopChat(String sessionId) {
        cancelledSessions.add(sessionId);

        UserAnswer pending = pendingAnswers.remove(sessionId);
        if (pending != null) {
            pending.cancel();
        }

        SseEmitter emitter = activeEmitters.remove(sessionId);
        if (emitter != null) {
            try {
                emitter.send("[STOPPED]用户已停止生成");
            } catch (Exception e) {
                log.debug("停止时发送消息失败（连接可能已断开）: {}", e.getMessage());
            }
            try {
                emitter.complete();
                log.info("成功停止会话: {}", sessionId);
                return true;
            } catch (Exception e) {
                log.error("停止会话失败: {}", sessionId, e);
                // emitter 已移除且取消标记已设置，视为停止成功
                return true;
            }
        }

        if (pending != null) {
            log.info("已取消等待用户回答的会话: {}", sessionId);
            return true;
        }

        log.warn("会话不存在或已结束: {}", sessionId);
        return false;
    }

    /**
     * 以流式方式执行智能体任务，并绑定到指定会话。
     */
    public SseEmitter runStreamWithSession(String userPrompt, String sessionId) {
        resourcesCleaned.set(false);
        SseEmitter sseEmitter = new SseEmitter(SSE_TIMEOUT_MS);

        registerEmitter(sessionId, sseEmitter);
        setupEmitterCallbacks(sseEmitter, sessionId);

        CompletableFuture.runAsync(
                () -> executeStreamWithSession(userPrompt, sessionId, sseEmitter),
                agentTaskExecutor
        );

        return sseEmitter;
    }

    protected abstract void executeStreamWithSession(String userPrompt, String sessionId, SseEmitter sseEmitter);

    /**
     * 为 SSE 发射器设置超时和完成回调。
     * 实际资源释放走 {@link #cleanupSessionResources(String)}，与 finally 共用防重入。
     */
    protected void setupEmitterCallbacks(SseEmitter sseEmitter, String sessionId) {
        sseEmitter.onTimeout(() -> {
            log.warn("SSE connection timeout, sessionId={}", sessionId);
            cancelledSessions.add(sessionId);
            this.setState(AgentState.ERROR);
            removePendingAnswer(sessionId);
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
            cancelledSessions.add(sessionId);
            if (this.getState() == AgentState.RUNNING) {
                this.setState(AgentState.ERROR);
            }
            removePendingAnswer(sessionId);
            cleanupSessionResources(sessionId);
        });
    }

    /**
     * 幂等清理会话资源（emitter、pending、agent cleanup）。
     * 可在 finally / onCompletion / onTimeout 中安全重复调用。
     */
    protected void cleanupSessionResources(String sessionId) {
        if (!resourcesCleaned.compareAndSet(false, true)) {
            return;
        }
        removePendingAnswer(sessionId);
        unregisterEmitter(sessionId);
        this.cleanup();
    }

    @Override
    public void cleanup() {
        super.cleanup();
    }
}
