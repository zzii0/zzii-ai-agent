package com.nylg.zziiaiagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Agent 交互会话相关配置（SSE 超时、用户回答等待超时等）。
 * <p>
 * 注意：Manus SSE / stop / answer 状态保存在单机内存中，多实例部署需会话粘滞（sticky session）
 * 或保证 stop/answer 打到创建会话的同一 JVM。完整 Redis 跨实例方案留待后续。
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

    /** 已取消会话标记保留时间（毫秒），超时后清理以防无限增长 */
    private long cancelledTtlMs = 600_000L;

    /** 会话清理任务间隔（毫秒） */
    private long cleanupIntervalMs = 60_000L;
}
