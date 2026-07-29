package com.nylg.zziiaiagent.config;

import com.nylg.zziiaiagent.advisor.ContentFilterAdvisor;
import com.nylg.zziiaiagent.advisor.LoopDetectionAdvisor;
import com.nylg.zziiaiagent.advisor.MyLoggerAdvisor;
import com.nylg.zziiaiagent.mcp.McpToolMerger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Agent资源配置类，用于定义和初始化AI Agent运行所需的核心组件。
 * 包括日志记录增强器、循环检测增强器、共享ChatClient实例以及工具回调数组。
 * 这些Bean在整个应用生命周期中通常以单例形式存在，提高资源利用效率。
 */
@Configuration
@Slf4j
public class AgentResourceConfig {

    /**
     * Agent 异步任务线程池。
     * 避免 LLM 调用与 waitForAnswer 长时间阻塞占用 ForkJoinPool.commonPool。
     */
    @Bean(name = "agentTaskExecutor", destroyMethod = "shutdown")
    public ExecutorService agentTaskExecutor() {
        AtomicInteger threadNumber = new AtomicInteger(1);
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "agent-task-" + threadNumber.getAndIncrement());
            thread.setDaemon(false);
            return thread;
        };
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                4,
                16,
                60L,
                TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(100),
                threadFactory,
                new ThreadPoolExecutor.CallerRunsPolicy()
        );
        log.info("初始化 agentTaskExecutor（core=4, max=16, queue=100）");
        return executor;
    }

    /**
     * 创建日志记录增强器（Advisor）的Bean实例。
     * 该增强器用于在每次AI对话请求前后记录详细的日志信息，
     * 便于追踪调用链路、排查问题和监控系统运行状况。
     *
     * @return MyLoggerAdvisor 实例，包含日志记录逻辑
     */
    @Bean
    public MyLoggerAdvisor myLoggerAdvisor() {
        return new MyLoggerAdvisor();
    }

    /**
     * 创建循环检测增强器（Advisor）的Bean实例。
     * 该增强器用于检测并防止Agent在执行过程中出现无限循环调用，
     * 通过记录调用次数或上下文状态，在达到阈值时主动中断，保障系统稳定性。
     *
     * @return LoopDetectionAdvisor 实例，包含循环检测逻辑
     */
    @Bean
    public LoopDetectionAdvisor loopDetectionAdvisor() {
        return new LoopDetectionAdvisor();
    }

    /**
     * 创建违禁词过滤增强器（Advisor）的Bean实例。
     * 该增强器用于在对话请求发送前检测用户输入中的违禁内容，
     * 若检测到不当内容则直接拦截并返回拒绝响应，不转发给AI模型。
     *
     * @param securityProperties 注入的安全配置属性
     * @return ContentFilterAdvisor 实例，包含违禁词过滤逻辑
     */
    @Bean
    public ContentFilterAdvisor contentFilterAdvisor(SecurityProperties securityProperties) {
        return new ContentFilterAdvisor(securityProperties);
    }

    /**
     * 创建共享的ChatClient单例Bean。
     * ChatClient是Spring AI提供的核心客户端，用于与大模型进行交互。
     * 此处通过默认添加Advisor（违禁词过滤、日志和循环检测），为所有对话请求统一注入增强行为，
     * 避免在每个调用点重复配置，同时确保增强逻辑的全局一致性。
     *
     * @param dashscopeChatModel 注入的DashScope大模型实现（由Spring AI自动配置提供）
     * @param loggerAdvisor      注入的日志增强器
     * @param loopAdvisor        注入的循环检测增强器
     * @param contentFilterAdvisor 注入的违禁词过滤增强器
     * @return 配置好的ChatClient单例实例
     */
    @Bean
    public ChatClient sharedChatClient(ChatModel dashscopeChatModel,
                                       MyLoggerAdvisor loggerAdvisor,
                                       LoopDetectionAdvisor loopAdvisor,
                                       ContentFilterAdvisor contentFilterAdvisor) {
        log.info("初始化共享 ChatClient（单例）");
        return ChatClient.builder(dashscopeChatModel)
                .defaultAdvisors(contentFilterAdvisor, loggerAdvisor, loopAdvisor)
                .build();
    }

    /**
     * 创建合并后的工具回调数组（ToolCallback[]）单例Bean。
     * 该Bean整合了两类工具来源：
     * 1. 通过常规方式注册的工具（allTools，可能来自@Tool注解或手动配置）
     * 2. 通过MCP（Model Context Protocol）提供的工具回调（mcpToolCallbackProvider）
     * 利用McpToolMerger进行去重或合并，确保Agent能够使用所有可用的工具，
     * 同时避免重复注册，提高工具管理效率。
     *
     * @param toolMerger                注入的工具合并器，负责合并逻辑
     * @param allTools                  注入的常规工具回调数组（由Spring容器自动收集）
     * @param mcpToolCallbackProvider   注入的MCP工具回调提供者，用于获取MCP来源的工具
     * @return 合并后的完整工具回调数组，供Agent调用时使用
     */
    @Bean
    public ToolCallback[] sharedTools(McpToolMerger toolMerger,
                                      ToolCallback[] allTools,
                                      ToolCallbackProvider mcpToolCallbackProvider) {
        log.info("初始化合并工具数组（单例）");
        return toolMerger.mergeTools(allTools, mcpToolCallbackProvider);
    }
}