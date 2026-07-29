package com.nylg.zziiaiagent.controller;

import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import com.nylg.zziiaiagent.agent.session.UserAnswer;
import com.nylg.zziiaiagent.agent.zziiManus;
import com.nylg.zziiaiagent.common.BaseResponse;
import com.nylg.zziiaiagent.common.ResultUtils;
import com.nylg.zziiaiagent.constant.FileConstant;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.exception.ThrowUtils;
import com.nylg.zziiaiagent.security.PromptInjectionFilter;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import com.nylg.zziiaiagent.app.loveApp;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/ai")
@Slf4j
public class AIcontroller {

    @Resource
    private loveApp loveApp;

    // Spring应用上下文
    @Resource
    private ApplicationContext applicationContext;

    // 提示注入过滤器
    @Resource
    private PromptInjectionFilter promptInjectionFilter;

    @Resource
    private AgentSessionManager sessionManager;

    /**
     * 同步调用恋爱助手进行聊天
     * @param message 用户发送的消息内容
     * @param chatId 聊天会话ID，用于区分不同的对话上下文
     * @return 包含AI回复的响应对象
     */
    @GetMapping("/love_app/chat/sync")
    public BaseResponse<String> doChatWithLoveAppSync(String message, String chatId) {
        ThrowUtils.throwIfEmpty(message, ErrorCode.PARAMS_ERROR, "消息内容不能为空");
        ThrowUtils.throwIfEmpty(chatId, ErrorCode.PARAMS_ERROR, "聊天ID不能为空");

        if (!promptInjectionFilter.isSafe(message)) {
            throw new BusinessException(ErrorCode.PROMPT_INJECTION_DETECTED);
        }

        String response = loveApp.doChat(message, chatId);
        return ResultUtils.success(response);
    }


    /**
     * 使用SSE流式调用恋爱助手进行聊天
     * @param message 用户发送的消息内容
     * @param chatId 聊天会话ID，用于区分不同的对话上下文
     * @return 流式返回的AI回复内容
     */
    @GetMapping(value = "/love_app/chat/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> doChatWithLoveAppSSE(String message, String chatId) {
        try {
            ThrowUtils.throwIfEmpty(message, ErrorCode.PARAMS_ERROR, "消息内容不能为空");
            ThrowUtils.throwIfEmpty(chatId, ErrorCode.PARAMS_ERROR, "聊天ID不能为空");

            if (!promptInjectionFilter.isSafe(message)) {
                String errorJson = "{\"code\":" + ErrorCode.PROMPT_INJECTION_DETECTED.getCode() +
                        ",\"message\":\"" + ErrorCode.PROMPT_INJECTION_DETECTED.getMessage() + "\"}";
                return Flux.just(errorJson);
            }

            return loveApp.doChatByStream(message, chatId);
        } catch (BusinessException e) {
            String errorJson = "{\"code\":" + e.getCode() + ",\"message\":\"" + e.getMessage() + "\"}";
            return Flux.just(errorJson);
        } catch (Exception e) {
            log.error("SSE聊天接口异常", e);
            String errorJson = "{\"code\":" + ErrorCode.SYSTEM_ERROR.getCode() +
                    ",\"message\":\"系统内部异常\"}";
            return Flux.just(errorJson);
        }
    }


    /**
     * 使用Server-Sent Event格式流式调用恋爱助手进行聊天
     * @param message 用户发送的消息内容
     * @param chatId 聊天会话ID，用于区分不同的对话上下文
     * @return 包含SSE事件的流式响应
     */
    @GetMapping(value = "/love_app/chat/server_sent_event")
    public Flux<ServerSentEvent<String>> doChatWithLoveAppServerSentEvent(String message, String chatId) {
        try {
            ThrowUtils.throwIfEmpty(message, ErrorCode.PARAMS_ERROR, "消息内容不能为空");
            ThrowUtils.throwIfEmpty(chatId, ErrorCode.PARAMS_ERROR, "聊天ID不能为空");

            if (!promptInjectionFilter.isSafe(message)) {
                String errorJson = "{\"code\":" + ErrorCode.PROMPT_INJECTION_DETECTED.getCode() +
                        ",\"message\":\"" + ErrorCode.PROMPT_INJECTION_DETECTED.getMessage() + "\"}";
                ServerSentEvent<String> errorEvent = ServerSentEvent.<String>builder()
                        .data(errorJson)
                        .build();
                return Flux.just(errorEvent);
            }

            return loveApp.doChatByStream(message, chatId)
                    .map(chunk -> ServerSentEvent.<String>builder()
                            .data(chunk)
                            .build());
        } catch (BusinessException e) {
            String errorJson = "{\"code\":" + e.getCode() + ",\"message\":\"" + e.getMessage() + "\"}";
            ServerSentEvent<String> errorEvent = ServerSentEvent.<String>builder()
                    .data(errorJson)
                    .build();
            return Flux.just(errorEvent);
        } catch (Exception e) {
            log.error("ServerSentEvent聊天接口异常", e);
            String errorJson = "{\"code\":" + ErrorCode.SYSTEM_ERROR.getCode() +
                    ",\"message\":\"系统内部异常\"}";
            ServerSentEvent<String> errorEvent = ServerSentEvent.<String>builder()
                    .data(errorJson)
                    .build();
            return Flux.just(errorEvent);
        }
    }


    /**
     * 使用SseEmitter实现流式调用恋爱助手进行聊天
     * @param message 用户发送的消息内容
     * @param chatId 聊天会话ID，用于区分不同的对话上下文
     * @return SSE发射器对象，用于异步推送数据
     */
    @GetMapping(value = "/love_app/chat/sse_emitter")
    public SseEmitter doChatWithLoveAppServerSseEmitter(String message, String chatId) {
        SseEmitter sseEmitter = new SseEmitter(180000L);

        try {
            ThrowUtils.throwIfEmpty(message, ErrorCode.PARAMS_ERROR, "消息内容不能为空");
            ThrowUtils.throwIfEmpty(chatId, ErrorCode.PARAMS_ERROR, "聊天ID不能为空");


            if (!promptInjectionFilter.isSafe(message)) {
                String errorJson = "{\"code\":" + ErrorCode.PROMPT_INJECTION_DETECTED.getCode() +
                        ",\"message\":\"" + ErrorCode.PROMPT_INJECTION_DETECTED.getMessage() + "\"}";
                sseEmitter.send(errorJson);
                sseEmitter.complete();
                return sseEmitter;
            }

            loveApp.doChatByStream(message, chatId)
                    .subscribe(chunk -> {
                        try {
                            sseEmitter.send(chunk);
                        } catch (IOException e) {
                            sseEmitter.completeWithError(e);
                        }
                    }, sseEmitter::completeWithError, sseEmitter::complete);
        } catch (BusinessException e) {
            try {
                String errorJson = "{\"code\":" + e.getCode() + ",\"message\":\"" + e.getMessage() + "\"}";
                sseEmitter.send(errorJson);
                sseEmitter.complete();
            } catch (IOException ioException) {
                sseEmitter.completeWithError(ioException);
            }
        } catch (Exception e) {
            log.error("SseEmitter聊天接口异常", e);
            try {
                String errorJson = "{\"code\":" + ErrorCode.SYSTEM_ERROR.getCode() +
                        ",\"message\":\"系统内部异常\"}";
                sseEmitter.send(errorJson);
                sseEmitter.complete();
            } catch (IOException ioException) {
                sseEmitter.completeWithError(ioException);
            }
        }

        return sseEmitter;
    }


    /**
     * 调用Manus智能体进行聊天，返回SSE流式响应
     * @param message 用户发送的消息内容
     * @param chatId 聊天会话ID，用于区分不同的对话上下文
     * @return SSE发射器对象，用于异步推送智能体的响应
     */
    @GetMapping(value = "/manus/chat")
    public SseEmitter doChatWithManus(String message, String chatId) {
        try {
            ThrowUtils.throwIfEmpty(message, ErrorCode.PARAMS_ERROR, "消息内容不能为空");
            ThrowUtils.throwIfEmpty(chatId, ErrorCode.PARAMS_ERROR, "聊天ID不能为空");

            if (!promptInjectionFilter.isSafe(message)) {
                return sendErrorSse(
                        ErrorCode.PROMPT_INJECTION_DETECTED.getCode(),
                        ErrorCode.PROMPT_INJECTION_DETECTED.getMessage()
                );
            }

            zziiManus zziiManus = applicationContext.getBean(zziiManus.class);
            return zziiManus.runStreamWithSession(message, chatId);
        } catch (BusinessException e) {
            return sendErrorSse(e.getCode(), e.getMessage());
        } catch (Exception e) {
            log.error("获取zziiManus实例失败", e);
            return sendErrorSse(ErrorCode.SYSTEM_ERROR.getCode(), "智能体初始化失败");
        }
    }

    /**
     * 仅在错误路径创建短生命周期 SseEmitter，避免成功路径创建后丢弃造成泄漏。
     */
    private SseEmitter sendErrorSse(int code, String message) {
        SseEmitter sseEmitter = new SseEmitter(sessionManager.getErrorSseTimeoutMs());
        try {
            String errorJson = "{\"code\":" + code + ",\"message\":\"" + message + "\"}";
            sseEmitter.send(errorJson);
            sseEmitter.complete();
        } catch (IOException ioException) {
            sseEmitter.completeWithError(ioException);
        }
        return sseEmitter;
    }


    /**
     * 停止Manus智能体的回复
     * @param sessionId
     * @return
     */
    @PostMapping("/manus/stop")
    public BaseResponse<String> stopChatWithManus(String sessionId) {
        ThrowUtils.throwIfEmpty(sessionId, ErrorCode.PARAMS_ERROR, "会话ID不能为空");

        boolean success = sessionManager.stopChat(sessionId);
        if (success) {
            return ResultUtils.success("已停止AI回复");
        } else {
            throw new BusinessException(ErrorCode.SESSION_EXPIRED_ERROR, "会话不存在或已结束");
        }
    }


    /**
     * 提交用户对Manus智能体问题的回答
     * @param sessionId 会话ID，标识当前交互会话
     * @param answer 用户的回答内容
     * @return 操作结果响应
     */
    @GetMapping(value = "/manus/answer")
    public BaseResponse<String> submitUserAnswer(String sessionId, String answer) {
        ThrowUtils.throwIfEmpty(sessionId, ErrorCode.PARAMS_ERROR, "会话ID不能为空");
        ThrowUtils.throwIfEmpty(answer, ErrorCode.PARAMS_ERROR, "回答内容不能为空");

        UserAnswer pendingAnswer = sessionManager.getPendingAnswer(sessionId);
        ThrowUtils.throwIfNull(pendingAnswer, ErrorCode.SESSION_EXPIRED_ERROR,
                "该会话没有待回答的问题或会话已过期");

        boolean accepted = sessionManager.submitAnswer(sessionId, answer);
        if (!accepted) {
            throw new BusinessException(ErrorCode.SESSION_EXPIRED_ERROR,
                    "该会话没有待回答的问题或会话已过期");
        }
        return ResultUtils.success("回答已接收");
    }

    /**
     * 下载服务器上的文件
     * @param filePath 文件的相对路径
     * @return 包含文件资源的HTTP响应实体
     */
    @GetMapping("/download")
    public ResponseEntity<FileSystemResource> downloadFile(@RequestParam String filePath) {
        ThrowUtils.throwIfEmpty(filePath, ErrorCode.PARAMS_ERROR, "文件路径不能为空");

        String fullPath = FileConstant.FILE_SAVE_DIR + "/" + filePath;
        File file = new File(fullPath);

        ThrowUtils.throwIf(!file.exists(), ErrorCode.FILE_NOT_FOUND_ERROR, "文件不存在: " + filePath);

        try {
            FileSystemResource resource = new FileSystemResource(file);
            String fileName = file.getName();
            String encodedFileName = URLEncoder.encode(fileName, StandardCharsets.UTF_8.toString());

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.setContentDispositionFormData("attachment", encodedFileName);
            headers.add(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Content-Disposition");

            return ResponseEntity.ok()
                    .headers(headers)
                    .body(resource);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.FILE_DOWNLOAD_ERROR, "文件下载失败: " + e.getMessage());
        }
    }

}
