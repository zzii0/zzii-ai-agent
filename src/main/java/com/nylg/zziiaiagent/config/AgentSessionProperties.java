package com.nylg.zziiaiagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Agent 交互会话相关配置（SSE 超时、用户回答等待超时等）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.session")
public class AgentSessionProperties {

    /** SSE 连接超时（毫秒） */
    private long sseTimeoutMs = 300_000L;

    /** 等待用户回答超时（毫秒） */
    private long userAnswerTimeoutMs = 300_000L;

    /** 错误响应 SSE 超时（毫秒） */
    private long errorSseTimeoutMs = 30_000L;
}
