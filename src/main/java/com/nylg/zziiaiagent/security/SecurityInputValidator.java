package com.nylg.zziiaiagent.security;

import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.exception.ThrowUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * 聊天入参与提示词注入校验的统一入口。
 */
@Component
public class SecurityInputValidator {

    @Resource
    private PromptInjectionFilter promptInjectionFilter;

    public void requireChatParams(String message, String chatId) {
        ThrowUtils.throwIfBlank(message, ErrorCode.PARAMS_ERROR, "消息内容不能为空");
        ThrowUtils.throwIfBlank(chatId, ErrorCode.PARAMS_ERROR, "聊天ID不能为空");
        requireSafePrompt(message);
    }

    public void requireSafePrompt(String input) {
        if (!promptInjectionFilter.isSafe(input)) {
            throw new BusinessException(ErrorCode.PROMPT_INJECTION_DETECTED);
        }
    }
}
