package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.AgentState;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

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

    /**
     * 用户提问标记，AI 响应中包含此标记表示需要用户输入。
     * 格式：固定前缀 "[ASK_USER]" + 问题内容（后续部分）。
     * 解析时通过检测此前缀提取问题。
     */
    private static final String ASK_USER_MARKER = "[ASK_USER]";

    /**
     * 待回答问题的会话映射表
     * Key: sessionId（会话唯一标识）
     * Value: UserAnswer 对象（封装回答状态与同步机制）
     * 用于在多个并发会话中隔离等待回答的状态。
     */
    private static final Map<String, UserAnswer> pendingAnswers = new ConcurrentHashMap<>();

    /**
     * 活跃的 SSE 发射器映射表
     * Key: sessionId
     * Value: SseEmitter（用于向客户端推送流式数据）
     * 用于管理所有正在进行的 SSE 连接，支持主动关闭。
     */
    protected static final Map<String, SseEmitter> activeEmitters = new ConcurrentHashMap<>();

    /**
     * 用户回答封装类
     * 提供同步等待和异步通知机制，实现线程间的通信。
     * 智能体线程调用 waitForAnswer() 阻塞，直到用户线程通过 setAnswer() 唤醒。
     */
    public static class UserAnswer {
        private String answer;          // 用户回答内容
        private volatile boolean answered; // 是否已收到回答，volatile 保证可见性

        /**
         * 构造一个未回答状态的实例。
         */
        public UserAnswer() {
            this.answered = false;
        }

        /**
         * 阻塞等待用户回答，直到收到回答或超时。
         *
         * @param timeoutMs 超时时间（毫秒）
         * @return 用户回答内容，若超时或线程被中断则返回 null
         */
        public synchronized String waitForAnswer(long timeoutMs) {
            long startTime = System.currentTimeMillis();
            while (!answered) {
                try {
                    long remaining = timeoutMs - (System.currentTimeMillis() - startTime);
                    if (remaining <= 0) {
                        return null; // 超时
                    }
                    wait(remaining); // 等待剩余时间，收到 notify 或超时自动唤醒
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); // 恢复中断状态
                    return null; // 被中断则退出
                }
            }
            return answer;
        }

        /**
         * 设置用户回答并通知所有等待线程。
         * 该方法由外部（如 Controller）调用，以提交用户输入。
         *
         * @param answer 用户回答内容
         */
        public synchronized void setAnswer(String answer) {
            this.answer = answer;
            this.answered = true;
            notifyAll(); // 唤醒所有等待的线程
        }

    }

    /**
     * 构造函数，传入可用的工具回调。
     *
     * @param availableTools 智能体可调用的工具数组
     */
    public InteractiveAgent(ToolCallback[] availableTools) {
        super(availableTools);
    }

    /**
     * 重写思考方法，保留父类逻辑，并提供扩展点。
     * 当前直接调用父类 think()，子类可重写以增加交互逻辑。
     *
     * @return true 表示需要执行行动，false 表示无需行动
     */
    @Override
    public boolean think() {
        boolean needAct = super.think();
        return needAct;
    }

    /**
     * 从 AI 响应文本中提取需要用户回答的问题。
     * 检测是否包含 [ASK_USER] 标记，若包含则提取标记后的内容作为问题。
     *
     * @param aiResponse AI 生成的响应文本
     * @return 提取的问题字符串，若没有标记则返回 null
     */
    public static String extractQuestion(String aiResponse) {
        // 检查是否包含 [ASK_USER] 标记
        if (aiResponse == null || !aiResponse.contains(ASK_USER_MARKER)) {
            return null;
        }
        // 从标记位置开始截取问题
        int markerIndex = aiResponse.indexOf(ASK_USER_MARKER);
        //然后去掉截取出来的字符串前后多余的空格、换行等空白字符，让结果更干净
        String question = aiResponse.substring(markerIndex + ASK_USER_MARKER.length()).trim();
        return question;
    }

    /**
     * 为指定会话创建一个待回答的问题对象，并存入映射表。
     * 通常在需要暂停执行并等待用户输入时调用。
     *
     * @param sessionId 会话唯一标识
     * @return 新创建的 UserAnswer 对象，可用于后续等待
     */
    public static UserAnswer createPendingQuestion(String sessionId) {
        UserAnswer userAnswer = new UserAnswer();
        pendingAnswers.put(sessionId, userAnswer);
        return userAnswer;
    }

    /**
     * 提交用户回答到指定会话。
     * 由前端通过 API 调用触发，将用户的输入设置到对应的 UserAnswer 中，
     * 从而唤醒等待的智能体线程。
     *
     * @param sessionId 会话唯一标识
     * @param answer    用户输入的回答内容
     */
    public static void submitAnswer(String sessionId, String answer) {
        UserAnswer userAnswer = pendingAnswers.get(sessionId);
        if (userAnswer != null) {
            userAnswer.setAnswer(answer);
        }
    }

    /**
     * 获取指定会话的待回答问题对象。
     *
     * @param sessionId 会话唯一标识
     * @return UserAnswer 对象，若不存在则返回 null
     */
    public static UserAnswer getPendingAnswer(String sessionId) {
        return pendingAnswers.get(sessionId);
    }

    /**
     * 移除已完成或超时的会话，防止内存泄漏。
     * 应在处理完用户回答后（无论正常或异常）调用此方法清理资源。
     *
     * @param sessionId 会话唯一标识
     */
    public static void removePendingAnswer(String sessionId) {
        pendingAnswers.remove(sessionId);
    }

    /**
     * 注册一个 SSE 发射器到当前会话。
     * 用于将流式输出与特定会话关联。
     *
     * @param sessionId 会话唯一标识
     * @param emitter   SseEmitter 实例
     */
    public static void registerEmitter(String sessionId, SseEmitter emitter) {
        activeEmitters.put(sessionId, emitter);
        log.info("注册SSE会话: {}", sessionId);
    }

    /**
     * 注销指定会话的 SSE 发射器。
     * 当连接完成或超时时调用，从映射表中移除。
     *
     * @param sessionId 会话唯一标识
     */
    public static void unregisterEmitter(String sessionId) {
        SseEmitter removed = activeEmitters.remove(sessionId);
        if (removed != null) {
            log.info("注销SSE会话: {}", sessionId);
        }
    }

    /**
     * 主动停止指定会话的 SSE 流式输出。
     * 通过调用 SseEmitter.complete() 来结束连接。
     *
     * @param sessionId 会话唯一标识
     * @return true 表示成功停止，false 表示会话不存在或停止失败
     */
    public static boolean stopChat(String sessionId) {
        SseEmitter emitter = activeEmitters.get(sessionId);
        if (emitter != null) {
            try {
                emitter.complete();
                log.info("成功停止会话: {}", sessionId);
                return true;
            } catch (Exception e) {
                log.error("停止会话失败: {}", sessionId, e);
                return false;
            }
        } else {
            log.warn("会话不存在或已结束: {}", sessionId);
            return false;
        }
    }

    /**
     * 以流式方式执行智能体任务，并绑定到指定会话。
     * 创建一个 SseEmitter，注册到会话，然后异步执行任务。
     * 前端可通过该发射器接收流式响应。
     *
     * @param userPrompt 用户输入的提示词
     * @param sessionId  会话唯一标识
     * @return SseEmitter 实例，用于与客户端通信
     */
    public SseEmitter runStreamWithSession(String userPrompt, String sessionId) {
        // 设置超时时间（300秒），可根据实际调整
        SseEmitter sseEmitter = new SseEmitter(300000L);

        // 注册发射器
        registerEmitter(sessionId, sseEmitter);

        // 异步执行智能体逻辑，避免阻塞主线程
        CompletableFuture.runAsync(() -> {
            executeStreamWithSession(userPrompt, sessionId, sseEmitter);
        });

        // 设置发射器的回调，处理超时和完成事件
        setupEmitterCallbacks(sseEmitter, sessionId);

        return sseEmitter;
    }

    /**
     * 子类实现具体的流式执行逻辑。
     * 在此方法中，智能体会进行推理、工具调用，并可向用户提问（通过 [ASK_USER]）。
     * 执行过程中通过 sseEmitter 发送事件。
     *
     * @param userPrompt 用户提示
     * @param sessionId  会话ID
     * @param sseEmitter SSE 发射器
     */
    protected abstract void executeStreamWithSession(String userPrompt, String sessionId, SseEmitter sseEmitter);

    /**
     * 为 SSE 发射器设置超时和完成回调，以清理资源。
     *
     * @param sseEmitter SSE 发射器
     * @param sessionId  会话ID
     */
    protected void setupEmitterCallbacks(SseEmitter sseEmitter, String sessionId) {
        // 超时回调：将状态置为错误，注销发射器，清理资源
        sseEmitter.onTimeout(() -> {
            this.setState(AgentState.ERROR);
            unregisterEmitter(sessionId);
            this.cleanup();
            log.warn("SSE connection timeout");
        });

        // 完成回调：若仍在运行则置为完成，注销发射器，清理资源
        sseEmitter.onCompletion(() -> {
            if (this.getState() == AgentState.RUNNING) {
                this.setState(AgentState.FINISHED);
            }
            unregisterEmitter(sessionId);
            this.cleanup();
            log.info("SSE connection completed");
        });
    }

    /**
     * 清理资源。
     * 调用父类的 cleanup 方法，关闭输入流阅读器等。
     * 子类可重写以释放更多资源。
     */
    @Override
    public void cleanup() {
        super.cleanup();
        // 可在此添加额外的清理逻辑，如关闭数据库连接等
    }
}