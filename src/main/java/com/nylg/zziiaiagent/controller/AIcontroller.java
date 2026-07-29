package com.nylg.zziiaiagent.controller;

import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import com.nylg.zziiaiagent.agent.session.UserAnswer;
import com.nylg.zziiaiagent.agent.zziiManus;
import com.nylg.zziiaiagent.app.loveApp;
import com.nylg.zziiaiagent.common.BaseResponse;
import com.nylg.zziiaiagent.common.ResultUtils;
import com.nylg.zziiaiagent.common.SseErrorSupport;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.exception.ThrowUtils;
import com.nylg.zziiaiagent.security.SecurityInputValidator;
import com.nylg.zziiaiagent.util.SafePathUtil;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

@RestController
@RequestMapping("/ai")
@Slf4j
public class AIcontroller {

    @Resource
    private loveApp loveApp;

    @Resource
    private ApplicationContext applicationContext;

    @Resource
    private SecurityInputValidator securityInputValidator;

    @Resource
    private AgentSessionManager sessionManager;

    @Resource
    private SseErrorSupport sseErrorSupport;

    @GetMapping("/love_app/chat/sync")
    public BaseResponse<String> doChatWithLoveAppSync(String message, String chatId) {
        securityInputValidator.requireChatParams(message, chatId);
        String response = loveApp.doChat(message, chatId);
        return ResultUtils.success(response);
    }

    @GetMapping(value = "/love_app/chat/sse", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> doChatWithLoveAppSSE(String message, String chatId) {
        try {
            securityInputValidator.requireChatParams(message, chatId);
            return loveApp.doChatByStream(message, chatId);
        } catch (BusinessException e) {
            return sseErrorSupport.fluxError(e);
        } catch (Exception e) {
            log.error("SSE聊天接口异常", e);
            return sseErrorSupport.fluxError(ErrorCode.SYSTEM_ERROR, "系统内部异常");
        }
    }

    @GetMapping(value = "/love_app/chat/server_sent_event")
    public Flux<ServerSentEvent<String>> doChatWithLoveAppServerSentEvent(String message, String chatId) {
        try {
            securityInputValidator.requireChatParams(message, chatId);
            return loveApp.doChatByStream(message, chatId)
                    .map(chunk -> ServerSentEvent.<String>builder().data(chunk).build());
        } catch (BusinessException e) {
            return sseErrorSupport.sseEventError(e);
        } catch (Exception e) {
            log.error("ServerSentEvent聊天接口异常", e);
            return sseErrorSupport.sseEventError(ErrorCode.SYSTEM_ERROR, "系统内部异常");
        }
    }

    @GetMapping(value = "/love_app/chat/sse_emitter")
    public SseEmitter doChatWithLoveAppServerSseEmitter(String message, String chatId) {
        try {
            securityInputValidator.requireChatParams(message, chatId);
            SseEmitter sseEmitter = new SseEmitter(180000L);
            loveApp.doChatByStream(message, chatId)
                    .subscribe(chunk -> {
                        try {
                            sseEmitter.send(chunk);
                        } catch (IOException e) {
                            sseEmitter.completeWithError(e);
                        }
                    }, sseEmitter::completeWithError, sseEmitter::complete);
            return sseEmitter;
        } catch (BusinessException e) {
            return sseErrorSupport.emitterError(e);
        } catch (Exception e) {
            log.error("SseEmitter聊天接口异常", e);
            return sseErrorSupport.emitterError(ErrorCode.SYSTEM_ERROR, "系统内部异常");
        }
    }

    @GetMapping(value = "/manus/chat")
    public SseEmitter doChatWithManus(String message, String chatId) {
        try {
            securityInputValidator.requireChatParams(message, chatId);
            zziiManus zziiManus = applicationContext.getBean(zziiManus.class);
            return zziiManus.runStreamWithSession(message, chatId);
        } catch (BusinessException e) {
            return sseErrorSupport.emitterError(e);
        } catch (Exception e) {
            log.error("获取zziiManus实例失败", e);
            return sseErrorSupport.emitterError(ErrorCode.SYSTEM_ERROR, "智能体初始化失败");
        }
    }

    @PostMapping("/manus/stop")
    public BaseResponse<String> stopChatWithManus(String sessionId) {
        ThrowUtils.throwIfBlank(sessionId, ErrorCode.PARAMS_ERROR, "会话ID不能为空");

        boolean success = sessionManager.stopChat(sessionId);
        if (success) {
            return ResultUtils.success("已停止AI回复");
        }
        throw new BusinessException(ErrorCode.SESSION_EXPIRED_ERROR, "会话不存在或已结束");
    }

    /**
     * @deprecated 回答会出现在查询字符串中，请改用 POST /manus/answer
     */
    @Deprecated
    @GetMapping(value = "/manus/answer")
    public BaseResponse<String> submitUserAnswer(String sessionId, String answer) {
        return acceptUserAnswer(sessionId, answer);
    }

    /**
     * 推荐使用 POST，避免回答内容出现在查询字符串 / 访问日志中。
     */
    @PostMapping(value = "/manus/answer")
    public BaseResponse<String> submitUserAnswerPost(
            @RequestParam String sessionId,
            @RequestParam String answer) {
        return acceptUserAnswer(sessionId, answer);
    }

    private BaseResponse<String> acceptUserAnswer(String sessionId, String answer) {
        ThrowUtils.throwIfBlank(sessionId, ErrorCode.PARAMS_ERROR, "会话ID不能为空");
        ThrowUtils.throwIfBlank(answer, ErrorCode.PARAMS_ERROR, "回答内容不能为空");
        securityInputValidator.requireSafePrompt(answer);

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

    @GetMapping("/download")
    public ResponseEntity<FileSystemResource> downloadFile(@RequestParam String filePath) {
        ThrowUtils.throwIfBlank(filePath, ErrorCode.PARAMS_ERROR, "文件路径不能为空");

        Path safePath = SafePathUtil.resolveUnderSaveDir(filePath);
        ThrowUtils.throwIf(!Files.exists(safePath), ErrorCode.FILE_NOT_FOUND_ERROR, "文件不存在: " + filePath);

        try {
            FileSystemResource resource = new FileSystemResource(safePath);
            String encodedFileName = URLEncoder.encode(safePath.getFileName().toString(), StandardCharsets.UTF_8);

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
