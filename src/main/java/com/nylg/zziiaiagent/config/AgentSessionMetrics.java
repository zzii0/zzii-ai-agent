package com.nylg.zziiaiagent.config;

import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 注册 Manus 会话相关 Gauge，便于 Actuator /metrics 观测。
 */
@Component
@RequiredArgsConstructor
public class AgentSessionMetrics {

    private final MeterRegistry meterRegistry;
    private final AgentSessionManager sessionManager;

    @PostConstruct
    public void bind() {
        Gauge.builder("agent.session.active_emitters", sessionManager, AgentSessionManager::getActiveEmitterCount)
                .description("Active Manus SSE emitters")
                .register(meterRegistry);
        Gauge.builder("agent.session.pending_answers", sessionManager, AgentSessionManager::getPendingAnswerCount)
                .description("Manus sessions waiting for user answer")
                .register(meterRegistry);
        Gauge.builder("agent.session.cancelled", sessionManager, AgentSessionManager::getCancelledSessionCount)
                .description("Cancelled Manus session markers (TTL-bounded)")
                .register(meterRegistry);
    }
}
