package com.nylg.zziiaiagent.agent.session;

import com.nylg.zziiaiagent.agent.model.SseEventType;
import com.nylg.zziiaiagent.config.AgentSessionProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 交互会话管理：SSE 连接、用户回答等待、停止/取消信号。
 * 替代 InteractiveAgent 中的静态 Map，便于测试与后续扩展（如 Redis）。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AgentSessionManager {

    private final AgentSessionProperties properties;

    private final Map<String, UserAnswer> pendingAnswers = new ConcurrentHashMap<>();
    private final Map<String, SseEmitter> activeEmitters = new ConcurrentHashMap<>();
    private final Set<String> cancelledSessions = ConcurrentHashMap.newKeySet();

    public long getSseTimeoutMs() {
        return properties.getSseTimeoutMs();
    }

    public long getUserAnswerTimeoutMs() {
        return properties.getUserAnswerTimeoutMs();
    }

    public long getErrorSseTimeoutMs() {
        return properties.getErrorSseTimeoutMs();
    }

    public UserAnswer createPendingQuestion(String sessionId) {
        UserAnswer userAnswer = new UserAnswer();
        pendingAnswers.put(sessionId, userAnswer);
        return userAnswer;
    }

    public boolean submitAnswer(String sessionId, String answer) {
        if (isCancelled(sessionId)) {
            return false;
        }
        UserAnswer userAnswer = pendingAnswers.get(sessionId);
        if (userAnswer == null) {
            return false;
        }
        return userAnswer.setAnswer(answer);
    }

    public UserAnswer getPendingAnswer(String sessionId) {
        return pendingAnswers.get(sessionId);
    }

    public void removePendingAnswer(String sessionId) {
        UserAnswer removed = pendingAnswers.remove(sessionId);
        if (removed != null) {
            removed.cancel();
        }
    }

    public boolean isCancelled(String sessionId) {
        return cancelledSessions.contains(sessionId);
    }

    public boolean shouldStop(String sessionId) {
        return isCancelled(sessionId) || !activeEmitters.containsKey(sessionId);
    }

    public void registerEmitter(String sessionId, SseEmitter emitter) {
        cancelledSessions.remove(sessionId);
        activeEmitters.put(sessionId, emitter);
        log.info("注册SSE会话: {}", sessionId);
    }

    public void unregisterEmitter(String sessionId) {
        SseEmitter removed = activeEmitters.remove(sessionId);
        if (removed != null) {
            log.info("注销SSE会话: {}", sessionId);
        }
    }

    /**
     * 主动停止会话：标记取消、唤醒等待线程、推送停止事件并关闭 SSE。
     */
    public boolean stopChat(String sessionId) {
        cancelledSessions.add(sessionId);

        UserAnswer pending = pendingAnswers.remove(sessionId);
        if (pending != null) {
            pending.cancel();
        }

        SseEmitter emitter = activeEmitters.remove(sessionId);
        if (emitter != null) {
            try {
                emitter.send(SseEventType.STOPPED.stoppedMessage());
            } catch (Exception e) {
                log.debug("停止时发送消息失败（连接可能已断开）: {}", e.getMessage());
            }
            try {
                emitter.complete();
                log.info("成功停止会话: {}", sessionId);
                return true;
            } catch (Exception e) {
                log.error("停止会话失败: {}", sessionId, e);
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
     * 会话超时或错误时标记取消并清理 pending。
     */
    public void markCancelled(String sessionId) {
        cancelledSessions.add(sessionId);
        removePendingAnswer(sessionId);
    }

    public void clearCancelledFlag(String sessionId) {
        cancelledSessions.remove(sessionId);
    }
}
