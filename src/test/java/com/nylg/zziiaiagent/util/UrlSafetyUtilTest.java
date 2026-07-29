package com.nylg.zziiaiagent.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UrlSafetyUtilTest {

    @Test
    void rejectsBlankAndNonHttp() {
        assertNotNull(UrlSafetyUtil.validatePublicHttpUrl(null));
        assertNotNull(UrlSafetyUtil.validatePublicHttpUrl(" "));
        assertNotNull(UrlSafetyUtil.validatePublicHttpUrl("ftp://example.com/a"));
        assertNotNull(UrlSafetyUtil.validatePublicHttpUrl("file:///etc/passwd"));
    }

    @Test
    void rejectsLocalhost() {
        assertNotNull(UrlSafetyUtil.validatePublicHttpUrl("http://localhost/admin"));
        assertNotNull(UrlSafetyUtil.validatePublicHttpUrl("http://127.0.0.1/"));
    }

    @Test
    void acceptsPublicHttps() {
        // 若本机 DNS 不可用可能失败；仅断言方法不抛异常
        String result = UrlSafetyUtil.validatePublicHttpUrl("https://example.com/path");
        // example.com 通常可解析且非内网
        assertTrue(result == null || result.contains("无法解析"),
                "unexpected: " + result);
    }
}
