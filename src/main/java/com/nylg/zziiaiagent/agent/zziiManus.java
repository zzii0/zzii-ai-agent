package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.prompt.ManusPromptProvider;
import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import com.nylg.zziiaiagent.agent.stream.ManusStreamExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.Executor;

/**
 * zziiManus 是一个全能AI助手代理实现，继承自 {@link InteractiveAgent}。
 * 流式执行逻辑委托给 {@link ManusStreamExecutor}。
 */
@Component("zziiManus")
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
@Slf4j
public class zziiManus extends InteractiveAgent {

    private final ManusStreamExecutor streamExecutor;

    public zziiManus(ToolCallback[] sharedTools,
                     ChatClient sharedChatClient,
                     ManusPromptProvider manusPromptProvider,
                     @Qualifier("agentTaskExecutor") Executor agentTaskExecutor,
                     AgentSessionManager sessionManager,
                     ManusStreamExecutor streamExecutor) {
        super(sharedTools, agentTaskExecutor, sessionManager);
        this.streamExecutor = streamExecutor;
        this.setName("zziiManus");
        this.setSystemPrompt(manusPromptProvider.getSystemPrompt());
        this.setNextStepPrompt(manusPromptProvider.getNextStepPrompt());
        this.setMaxSteps(20);
        this.setChatClient(sharedChatClient);

        log.info("zziiManus 实例创建完成（原型作用域，会话隔离）");
    }

    @Override
    protected void executeStreamWithSession(String userPrompt, String sessionId, SseEmitter sseEmitter) {
        streamExecutor.execute(this, userPrompt, sessionId, sseEmitter);
    }
}
