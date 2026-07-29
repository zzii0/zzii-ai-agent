package com.nylg.zziiaiagent.common;

import com.nylg.zziiaiagent.agent.session.AgentSessionManager;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;

/**
 * 控制器层 SSE / Flux 错误响应统一封装。
 */
@Component
public class SseErrorSupport {

    private final long errorSseTimeoutMs;

    public SseErrorSupport(AgentSessionManager sessionManager) {
        this.errorSseTimeoutMs = sessionManager.getErrorSseTimeoutMs();
    }

    public Flux<String> fluxError(BusinessException e) {
        return Flux.just(StreamErrorHelper.toJson(e.getCode(), e.getMessage()));
    }

    public Flux<String> fluxError(ErrorCode errorCode, String message) {
        return Flux.just(StreamErrorHelper.toJson(errorCode, message));
    }

    public Flux<ServerSentEvent<String>> sseEventError(BusinessException e) {
        return Flux.just(toSseEvent(e.getCode(), e.getMessage()));
    }

    public Flux<ServerSentEvent<String>> sseEventError(ErrorCode errorCode, String message) {
        return Flux.just(toSseEvent(errorCode.getCode(), message));
    }

    public SseEmitter emitterError(BusinessException e) {
        return emitterError(e.getCode(), e.getMessage());
    }

    public SseEmitter emitterError(ErrorCode errorCode, String message) {
        return emitterError(errorCode.getCode(), message);
    }

    public SseEmitter emitterError(int code, String message) {
        SseEmitter sseEmitter = new SseEmitter(errorSseTimeoutMs);
        try {
            sseEmitter.send(StreamErrorHelper.toJson(code, message));
            sseEmitter.complete();
        } catch (IOException ioException) {
            sseEmitter.completeWithError(ioException);
        }
        return sseEmitter;
    }

    private ServerSentEvent<String> toSseEvent(int code, String message) {
        return ServerSentEvent.<String>builder()
                .data(StreamErrorHelper.toJson(code, message))
                .build();
    }
}
