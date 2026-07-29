package com.nylg.zziiaiagent.exception;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码到 HTTP 状态码的映射。
 */
public final class ErrorHttpStatusMapper {

    private ErrorHttpStatusMapper() {
    }

    public static HttpStatus toHttpStatus(int code) {
        return switch (code) {
            case 40000, 40001, 40003, 40004 -> HttpStatus.BAD_REQUEST;
            case 40100, 40101, 40102 -> HttpStatus.UNAUTHORIZED;
            case 40300 -> HttpStatus.FORBIDDEN;
            case 40400, 40401 -> HttpStatus.NOT_FOUND;
            case 42900 -> HttpStatus.TOO_MANY_REQUESTS;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    public static HttpStatus toHttpStatus(ErrorCode errorCode) {
        return toHttpStatus(errorCode.getCode());
    }

    /** 预期的客户端错误用 warn，系统错误用 error */
    public static boolean isClientError(int code) {
        return code >= 40000 && code < 50000;
    }
}
