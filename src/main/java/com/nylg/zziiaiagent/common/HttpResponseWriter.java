package com.nylg.zziiaiagent.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nylg.zziiaiagent.exception.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 拦截器等非 Controller 场景下的统一 JSON 错误写出。
 */
@Component
@Slf4j
public class HttpResponseWriter {

    private final ObjectMapper objectMapper;

    public HttpResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void writeError(HttpServletResponse response, HttpStatus status, ErrorCode errorCode, String message) {
        try {
            response.setStatus(status.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            BaseResponse<?> body = ResultUtils.error(errorCode, message);
            response.getWriter().write(objectMapper.writeValueAsString(body));
        } catch (IOException e) {
            log.warn("写出错误响应失败: {}", e.getMessage());
        }
    }

    public void writeError(HttpServletResponse response, HttpStatus status, ErrorCode errorCode) {
        writeError(response, status, errorCode, errorCode.getMessage());
    }
}
