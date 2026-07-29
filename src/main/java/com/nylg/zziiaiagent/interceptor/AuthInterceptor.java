package com.nylg.zziiaiagent.interceptor;

import com.nylg.zziiaiagent.common.HttpResponseWriter;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.exception.ErrorHttpStatusMapper;
import com.nylg.zziiaiagent.util.JwtUtil;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 认证拦截器。
 * <p>
 * 优先读取 Authorization 头；仅对无法自定义请求头的场景（EventSource SSE、文件下载链接）
 * 允许 query 参数 token，缩小泄露面。
 */
@Component
@Slf4j
public class AuthInterceptor implements HandlerInterceptor {

    @Resource
    private JwtUtil jwtUtil;

    @Resource
    private HttpResponseWriter httpResponseWriter;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (HttpMethod.OPTIONS.name().equals(request.getMethod())) {
            return true;
        }

        String token = extractBearerToken(request.getHeader("Authorization"));
        if (token == null && isQueryTokenAllowed(request)) {
            token = request.getParameter("token");
        }

        if (token == null || token.isBlank()) {
            log.warn("未登录访问: {} {}", request.getMethod(), request.getRequestURI());
            httpResponseWriter.writeError(response,
                    ErrorHttpStatusMapper.toHttpStatus(ErrorCode.NOT_LOGIN_ERROR),
                    ErrorCode.NOT_LOGIN_ERROR, "未登录，请先登录");
            return false;
        }

        if (!jwtUtil.validateToken(token)) {
            log.warn("Token无效或已过期: {} {}", request.getMethod(), request.getRequestURI());
            httpResponseWriter.writeError(response,
                    ErrorHttpStatusMapper.toHttpStatus(ErrorCode.NOT_LOGIN_ERROR),
                    ErrorCode.NOT_LOGIN_ERROR, "Token无效或已过期");
            return false;
        }

        Long userId = jwtUtil.getUserIdFromToken(token);
        String username = jwtUtil.getUsernameFromToken(token);
        request.setAttribute("userId", userId);
        request.setAttribute("username", username);
        return true;
    }

    private String extractBearerToken(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        if (authorization.startsWith("Bearer ")) {
            return authorization.substring(7).trim();
        }
        return authorization.trim();
    }

    /**
     * EventSource / 浏览器下载无法设置 Authorization 头，仅这些路径允许 ?token=。
     */
    private boolean isQueryTokenAllowed(HttpServletRequest request) {
        if (!HttpMethod.GET.name().equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String uri = request.getRequestURI();
        return uri.contains("/ai/manus/chat")
                || uri.contains("/ai/love_app/chat/sse")
                || uri.contains("/ai/download");
    }
}
