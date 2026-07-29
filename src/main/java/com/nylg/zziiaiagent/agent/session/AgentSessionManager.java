package com.nylg.zziiaiagent.agent.session;

import com.nylg.zziiaiagent.agent.model.SseEventType;
import com.nylg.zziiaiagent.config.AgentSessionProperties;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Agent 交互会话管理：SSE 连接、用户回答等待、停止/取消信号、会话归属。
 * <p>
 * 当前为单机内存实现。多实例部署时请使用 sticky session。
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AgentSessionManager {

    private final AgentSessionProperties properties;

    private final Map<String, UserAnswer> pendingAnswers = new ConcurrentHashMap<>();
    private final Map<String, SseEmitter> activeEmitters = new ConcurrentHashMap<>();
    /** sessionId -> 取消时间戳 */
    private final Map<String, Long> cancelledAt = new ConcurrentHashMap<>();
    /** sessionId -> 归属用户 */
    private final Map<String, Long> sessionOwners = new ConcurrentHashMap<>();

    public long getSseTimeoutMs() {
        return properties.getSseTimeoutMs();
    }

    public long getUserAnswerTimeoutMs() {
        return properties.getUserAnswerTimeoutMs();
    }

    public long getErrorSseTimeoutMs() {
        return properties.getErrorSseTimeoutMs();
    }

    public int getActiveEmitterCount() {
        return activeEmitters.size();
    }

    public int getPendingAnswerCount() {
        return pendingAnswers.size();
    }

    public int getCancelledSessionCount() {
        return cancelledAt.size();
    }

    /**
     * 开流前校验：活跃会话不可被其他用户抢占。
     */
    public void ensureCanOwn(String sessionId, Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        Long existingOwner = sessionOwners.get(sessionId);
        if (existingOwner != null
                && !existingOwner.equals(userId)
                && activeEmitters.containsKey(sessionId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "会话进行中且不属于当前用户");
        }
    }

    /**
     * 校验 stop/answer 操作者必须是会话所有者。
     */
    public void assertSessionOwner(String sessionId, Long userId) {
        if (userId == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        Long owner = sessionOwners.get(sessionId);
        if (owner == null) {
            throw new BusinessException(ErrorCode.SESSION_EXPIRED_ERROR, "会话不存在或已结束");
        }
        if (!owner.equals(userId)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权操作该会话");
        }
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
        return cancelledAt.containsKey(sessionId);
    }

    public boolean shouldStop(String sessionId) {
        return isCancelled(sessionId) || !activeEmitters.containsKey(sessionId);
    }

    public void registerEmitter(String sessionId, SseEmitter emitter, Long userId) {
        clearCancelledFlag(sessionId);
        if (userId != null) {
            sessionOwners.put(sessionId, userId);
        }

        SseEmitter previous = activeEmitters.put(sessionId, emitter);
        if (previous != null && previous != emitter) {
            log.info("替换已有SSE会话，关闭旧连接: {}", sessionId);
            try {
                previous.complete();
            } catch (Exception e) {
                log.debug("关闭旧SSE失败: {}", e.getMessage());
            }
        }
        log.info("注册SSE会话: {}, userId={}", sessionId, userId);
    }

    public void unregisterEmitter(String sessionId) {
        SseEmitter removed = activeEmitters.remove(sessionId);
        if (removed != null) {
            log.info("注销SSE会话: {}", sessionId);
        }
        // 归属随会话结束释放，避免长期占用 chatId
        if (!pendingAnswers.containsKey(sessionId)) {
            sessionOwners.remove(sessionId);
        }
    }

    /**
     * 主动停止会话：标记取消、唤醒等待线程、推送停止事件并关闭 SSE。
     */
    public boolean stopChat(String sessionId) {
        markCancelledOnly(sessionId);

        UserAnswer pending = pendingAnswers.remove(sessionId);
        if (pending != null) {
            pending.cancel();
        }

        SseEmitter emitter = activeEmitters.remove(sessionId);
        sessionOwners.remove(sessionId);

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

    public void markCancelled(String sessionId) {
        markCancelledOnly(sessionId);
        removePendingAnswer(sessionId);
    }

    public void clearCancelledFlag(String sessionId) {
        cancelledAt.remove(sessionId);
    }

    private void markCancelledOnly(String sessionId) {
        cancelledAt.put(sessionId, System.currentTimeMillis());
    }

    @Scheduled(fixedDelayString = "${agent.session.cleanup-interval-ms:60000}")
    public void cleanupExpiredCancelled() {
        long ttl = properties.getCancelledTtlMs();
        long now = System.currentTimeMillis();
        int removed = 0;
        Iterator<Map.Entry<String, Long>> iterator = cancelledAt.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, Long> entry = iterator.next();
            if (now - entry.getValue() > ttl) {
                iterator.remove();
                sessionOwners.remove(entry.getKey());
                removed++;
            }
        }
        if (removed > 0) {
            log.debug("清理过期取消会话标记: removed={}, remainingCancelled={}, activeEmitters={}, pending={}",
                    removed, cancelledAt.size(), activeEmitters.size(), pendingAnswers.size());
        }
    }
}
