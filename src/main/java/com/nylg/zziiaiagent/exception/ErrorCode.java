package com.nylg.zziiaiagent.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {

    SUCCESS(0, "ok"),
    PARAMS_ERROR(40000, "请求参数错误"),
    NOT_LOGIN_ERROR(40100, "未登录"),
    NO_AUTH_ERROR(40101, "无权限"),
    NOT_FOUND_ERROR(40400, "请求数据不存在"),
    FORBIDDEN_ERROR(40300, "禁止访问"),
    SYSTEM_ERROR(50000, "系统内部异常"),
    OPERATION_ERROR(50001, "操作失败"),

    AI_SERVICE_ERROR(50002, "AI服务调用失败"),
    AI_TIMEOUT_ERROR(50003, "AI响应超时"),
    FILE_NOT_FOUND_ERROR(40401, "文件不存在"),
    FILE_DOWNLOAD_ERROR(50004, "文件下载失败"),
    TOOL_EXECUTION_ERROR(50005, "工具执行失败"),
    SESSION_EXPIRED_ERROR(40102, "会话已过期"),
    INVALID_SESSION_ERROR(40001, "无效的会话ID"),

    PROMPT_INJECTION_DETECTED(40003, "检测到潜在的提示词注入攻击，请重新表述"),
    RATE_LIMIT_EXCEEDED(42900, "请求过于频繁，请稍后再试"),
    SECURITY_CHECK_FAILED(50006, "安全检查失败"),
    PROHIBITED_CONTENT_DETECTED(40004, "消息包含不当内容，请修改后重试");


    private final int code;

    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

}
