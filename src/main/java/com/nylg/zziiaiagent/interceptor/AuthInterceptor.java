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

        String token = request.getHeader("Authorization");
        if (token == null || token.isEmpty()) {
            token = request.getParameter("token");
        }

        if (token == null || token.isEmpty()) {
            log.warn("未登录访问: {} {}", request.getMethod(), request.getRequestURI());
            httpResponseWriter.writeError(response,
                    ErrorHttpStatusMapper.toHttpStatus(ErrorCode.NOT_LOGIN_ERROR),
                    ErrorCode.NOT_LOGIN_ERROR, "未登录，请先登录");
            return false;
        }

        if (token.startsWith("Bearer ")) {
            token = token.substring(7);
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
}
