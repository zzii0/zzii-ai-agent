package com.nylg.zziiaiagent.tools;

/**
 * 工具层统一结果文案，避免各 Tool 失败前缀不一致。
 */
public final class ToolResultHelper {

    private ToolResultHelper() {
    }

    public static String failure(String operation, String reason) {
        String safeReason = (reason == null || reason.isBlank()) ? "未知错误" : reason;
        return operation + "失败：" + safeReason;
    }

    public static String failure(String operation, Throwable e) {
        return failure(operation, ToolRetryHelper.lastCauseMessage(e));
    }

    public static String retryExhausted(String operation, int maxAttempts, Throwable e) {
        return failure(operation, "已达到最大重试次数（" + maxAttempts + "次）。错误：" + ToolRetryHelper.lastCauseMessage(e));
    }

    public static String blankParam(String operation, String paramName) {
        return failure(operation, paramName + "不能为空");
    }
}
