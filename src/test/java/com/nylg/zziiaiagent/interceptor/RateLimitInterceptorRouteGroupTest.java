package com.nylg.zziiaiagent.interceptor;

import com.nylg.zziiaiagent.config.SecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 限流按路由组隔离的轻量单测（不启动 Spring）。
 */
class RateLimitInterceptorRouteGroupTest {

    @Test
    void loveAppAndManusUseSeparateCounters() throws Exception {
        RateLimitInterceptor interceptor = new RateLimitInterceptor();
        SecurityProperties props = new SecurityProperties();
        props.getRateLimit().setEnabled(true);
        props.getRateLimit().setWindowSizeMs(60_000);
        props.getRateLimit().setLoveAppMaxRequests(2);
        props.getRateLimit().setManusMaxRequests(2);
        props.getRateLimit().setStrategy("ip");
        ReflectionTestUtils.setField(interceptor, "securityProperties", props);
        ReflectionTestUtils.setField(interceptor, "httpResponseWriter",
                new com.nylg.zziiaiagent.common.HttpResponseWriter(new com.fasterxml.jackson.databind.ObjectMapper()));

        MockHttpServletRequest love1 = new MockHttpServletRequest("GET", "/api/ai/love_app/chat/sse");
        love1.setRemoteAddr("1.2.3.4");
        MockHttpServletRequest love2 = new MockHttpServletRequest("GET", "/api/ai/love_app/chat/sse");
        love2.setRemoteAddr("1.2.3.4");
        MockHttpServletRequest love3 = new MockHttpServletRequest("GET", "/api/ai/love_app/chat/sse");
        love3.setRemoteAddr("1.2.3.4");
        MockHttpServletRequest manus = new MockHttpServletRequest("GET", "/api/ai/manus/chat");
        manus.setRemoteAddr("1.2.3.4");

        MockHttpServletResponse ok = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(love1, ok, new Object()));
        assertTrue(interceptor.preHandle(love2, ok, new Object()));
        assertFalse(interceptor.preHandle(love3, new MockHttpServletResponse(), new Object()));

        // manus 与 love_app 隔离，仍可通过
        assertTrue(interceptor.preHandle(manus, new MockHttpServletResponse(), new Object()));
    }
}
