package com.nylg.zziiaiagent.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThrowUtilsBlankTest {

    @Test
    void throwIfBlank_rejectsWhitespace() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> ThrowUtils.throwIfBlank("   ", ErrorCode.PARAMS_ERROR, "不能为空"));
        assertEquals("不能为空", ex.getMessage());
    }

    @Test
    void throwIfBlank_acceptsNonBlank() {
        assertDoesNotThrow(() -> ThrowUtils.throwIfBlank("ok", ErrorCode.PARAMS_ERROR));
    }

    @Test
    void throwIfEmpty_allowsWhitespace() {
        // 保持旧行为：空串拦截，空白不拦截（新路径应使用 throwIfBlank）
        assertDoesNotThrow(() -> ThrowUtils.throwIfEmpty("  ", ErrorCode.PARAMS_ERROR));
    }
}
