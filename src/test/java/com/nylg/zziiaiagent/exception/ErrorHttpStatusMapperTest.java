package com.nylg.zziiaiagent.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

class ErrorHttpStatusMapperTest {

    @Test
    void mapsBusinessCodesToHttpStatus() {
        assertEquals(HttpStatus.BAD_REQUEST, ErrorHttpStatusMapper.toHttpStatus(ErrorCode.PARAMS_ERROR));
        assertEquals(HttpStatus.UNAUTHORIZED, ErrorHttpStatusMapper.toHttpStatus(ErrorCode.NOT_LOGIN_ERROR));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ErrorHttpStatusMapper.toHttpStatus(ErrorCode.RATE_LIMIT_EXCEEDED));
        assertEquals(HttpStatus.NOT_FOUND, ErrorHttpStatusMapper.toHttpStatus(ErrorCode.FILE_NOT_FOUND_ERROR));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, ErrorHttpStatusMapper.toHttpStatus(ErrorCode.SYSTEM_ERROR));
    }

    @Test
    void distinguishesClientErrors() {
        assertTrue(ErrorHttpStatusMapper.isClientError(ErrorCode.PROMPT_INJECTION_DETECTED.getCode()));
        assertFalse(ErrorHttpStatusMapper.isClientError(ErrorCode.SYSTEM_ERROR.getCode()));
    }
}
