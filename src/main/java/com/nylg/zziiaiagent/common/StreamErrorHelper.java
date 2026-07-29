package com.nylg.zziiaiagent.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nylg.zziiaiagent.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 流式接口错误 JSON 构建，避免手写字符串导致引号未转义。
 */
@Slf4j
public final class StreamErrorHelper {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private StreamErrorHelper() {
    }

    public static String toJson(int code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message != null ? message : "");
        try {
            return OBJECT_MAPPER.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            log.warn("序列化流式错误响应失败: {}", e.getMessage());
            return "{\"code\":" + code + ",\"message\":\"error\"}";
        }
    }

    public static String toJson(ErrorCode errorCode) {
        return toJson(errorCode.getCode(), errorCode.getMessage());
    }

    public static String toJson(ErrorCode errorCode, String message) {
        return toJson(errorCode.getCode(), message);
    }
}
