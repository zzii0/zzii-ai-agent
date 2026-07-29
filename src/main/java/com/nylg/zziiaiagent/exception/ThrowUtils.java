package com.nylg.zziiaiagent.exception;

import java.util.Collection;

public class ThrowUtils {

    public static void throwIf(boolean condition, RuntimeException runtimeException) {
        if (condition) {
            throw runtimeException;
        }
    }

    public static void throwIf(boolean condition, ErrorCode errorCode) {
        throwIf(condition, new BusinessException(errorCode));
    }

    public static void throwIf(boolean condition, ErrorCode errorCode, String message) {
        throwIf(condition, new BusinessException(errorCode, message));
    }

    public static void throwIfNull(Object object, ErrorCode errorCode) {
        throwIf(object == null, errorCode);
    }

    public static void throwIfNull(Object object, ErrorCode errorCode, String message) {
        throwIf(object == null, errorCode, message);
    }

    public static void throwIfEmpty(String str, ErrorCode errorCode) {
        throwIf(str == null || str.isEmpty(), errorCode);
    }

    public static void throwIfEmpty(String str, ErrorCode errorCode, String message) {
        throwIf(str == null || str.isEmpty(), errorCode, message);
    }

    /**
     * 拒绝 null / 空串 / 仅空白字符。
     */
    public static void throwIfBlank(String str, ErrorCode errorCode) {
        throwIf(str == null || str.isBlank(), errorCode);
    }

    public static void throwIfBlank(String str, ErrorCode errorCode, String message) {
        throwIf(str == null || str.isBlank(), errorCode, message);
    }

    public static void throwIfEmpty(Collection<?> collection, ErrorCode errorCode) {
        throwIf(collection == null || collection.isEmpty(), errorCode);
    }
}

