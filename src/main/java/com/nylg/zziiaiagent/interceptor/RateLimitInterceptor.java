package com.nylg.zziiaiagent.interceptor;

import com.nylg.zziiaiagent.common.HttpResponseWriter;
import com.nylg.zziiaiagent.config.SecurityProperties;
import com.nylg.zziiaiagent.exception.ErrorCode;
import com.nylg.zziiaiagent.exception.ErrorHttpStatusMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 限流拦截器：按「客户端 + 路由组」隔离计数，避免 love_app 与 manus 互相挤占配额。
 */
@Slf4j
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    @Resource
    private SecurityProperties securityProperties;

    @Resource
    private HttpResponseWriter httpResponseWriter;

    private final ConcurrentHashMap<String, RateLimitInfo> rateLimitMap = new ConcurrentHashMap<>();

    private static class RateLimitInfo {
        AtomicInteger count;
        long windowStartTime;

        RateLimitInfo() {
            this.count = new AtomicInteger(1);
            this.windowStartTime = System.currentTimeMillis();
        }
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!securityProperties.getRateLimit().isEnabled()) {
            return true;
        }

        String uri = request.getRequestURI();
        String routeGroup = resolveRouteGroup(uri);
        String clientKey = getClientIdentifier(request) + "|" + routeGroup;
        int maxRequests = getMaxRequestsForRouteGroup(routeGroup);

        RateLimitInfo info = rateLimitMap.compute(clientKey, (key, existingInfo) -> {
            if (existingInfo == null) {
                return new RateLimitInfo();
            }

            long currentTime = System.currentTimeMillis();
            long elapsed = currentTime - existingInfo.windowStartTime;

            if (elapsed >= securityProperties.getRateLimit().getWindowSizeMs()) {
                existingInfo.count.set(1);
                existingInfo.windowStartTime = currentTime;
                return existingInfo;
            }
            existingInfo.count.incrementAndGet();
            return existingInfo;
        });

        if (info.count.get() > maxRequests) {
            log.warn("速率限制触发: client={}, path={}, count={}/{}",
                    clientKey, uri, info.count.get(), maxRequests);

            long remainingTime = securityProperties.getRateLimit().getWindowSizeMs() -
                    (System.currentTimeMillis() - info.windowStartTime);
            long retryAfterSeconds = Math.max(1, remainingTime / 1000);

            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            httpResponseWriter.writeError(
                    response,
                    ErrorHttpStatusMapper.toHttpStatus(ErrorCode.RATE_LIMIT_EXCEEDED),
                    ErrorCode.RATE_LIMIT_EXCEEDED,
                    "请求过于频繁，请在" + retryAfterSeconds + "秒后重试"
            );
            return false;
        }

        return true;
    }

    @Scheduled(fixedDelayString = "${security.rate-limit.cleanup-interval-ms:300000}")
    public void cleanupExpiredEntries() {
        long windowSize = securityProperties.getRateLimit().getWindowSizeMs();
        long now = System.currentTimeMillis();
        int removed = 0;
        Iterator<Map.Entry<String, RateLimitInfo>> iterator = rateLimitMap.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, RateLimitInfo> entry = iterator.next();
            if (now - entry.getValue().windowStartTime > windowSize * 2) {
                iterator.remove();
                removed++;
            }
        }
        if (removed > 0) {
            log.debug("限流缓存清理: removed={}, remaining={}", removed, rateLimitMap.size());
        }
    }

    private String getClientIdentifier(HttpServletRequest request) {
        String strategy = securityProperties.getRateLimit().getStrategy();
        if (strategy == null) {
            strategy = "ip";
        }

        String userId = extractUserId(request);
        String ip = extractIp(request);

        return switch (strategy.toLowerCase()) {
            case "user" -> userId != null ? "user:" + userId : "ip:" + ip;
            case "combination" -> userId != null ? "user:" + userId + "|ip:" + ip : "ip:" + ip;
            default -> "ip:" + ip;
        };
    }

    private String extractUserId(HttpServletRequest request) {
        Object userIdObj = request.getAttribute("userId");
        if (userIdObj == null) {
            return null;
        }
        String userId = userIdObj.toString();
        return userId.isEmpty() ? null : userId;
    }

    private String extractIp(HttpServletRequest request) {
        return request.getRemoteAddr();
    }

    private String resolveRouteGroup(String uri) {
        if (uri.contains("/manus/")) {
            return "manus";
        }
        if (uri.contains("/love_app/")) {
            return "love_app";
        }
        return "other";
    }

    private int getMaxRequestsForRouteGroup(String routeGroup) {
        return switch (routeGroup) {
            case "manus" -> securityProperties.getRateLimit().getManusMaxRequests();
            case "love_app" -> securityProperties.getRateLimit().getLoveAppMaxRequests();
            default -> securityProperties.getRateLimit().getLoveAppMaxRequests();
        };
    }
}
