package com.nylg.zziiaiagent.interceptor;

import com.nylg.zziiaiagent.config.SecurityProperties;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 限流拦截器
 */
@Slf4j
@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    // 限流配置
    @Resource
    private SecurityProperties securityProperties;

    // 用于存储每个客户端的限流信息
    private final ConcurrentHashMap<String, RateLimitInfo> rateLimitMap = new ConcurrentHashMap<>();

    // 限流信息
    private static class RateLimitInfo {
        // 请求次数计数器
        AtomicInteger count;
        // 窗口开始时间
        long windowStartTime;

        // 初始化请求次数计数器为1，窗口开始时间为当前时间
        RateLimitInfo() {
            this.count = new AtomicInteger(1);
            this.windowStartTime = System.currentTimeMillis();
        }
    }

    /**
     * 在请求处理之前进行拦截
     *
     * @param request  HTTP请求
     * @param response HTTP响应
     * @param handler  处理器
     * @return 如果返回true，则继续处理请求；如果返回false，则中断请求处理
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 如果限流功能未启用，则不进行限流
        if (!securityProperties.getRateLimit().isEnabled()) {
            return true;
        }

        // 获取客户端标识符
        String clientKey = getClientIdentifier(request);
        // 获取请求的URI
        String uri = request.getRequestURI();

        // 获取该路径的最大请求次数
        int maxRequests = getMaxRequestsForPath(uri);

        // 更新限流信息
        RateLimitInfo info = rateLimitMap.compute(clientKey, (key, existingInfo) -> {
            // 如果不存在则创建新的限流信息
            if (existingInfo == null) {
                return new RateLimitInfo();
            }

            // 计算时间窗口的持续时间
            long currentTime = System.currentTimeMillis();
            long elapsed = currentTime - existingInfo.windowStartTime;

            // 如果时间窗口已过，则重置请求次数计数器和窗口开始时间
            if (elapsed >= securityProperties.getRateLimit().getWindowSizeMs()) {
                existingInfo.count.set(1);
                existingInfo.windowStartTime = currentTime;
                return existingInfo;
            }
            // 增加请求次数计数器
            existingInfo.count.incrementAndGet();
            // 返回更新后的限流信息
            return existingInfo;
        });

        // 如果请求次数超过最大限制，则触发限流
        if (info.count.get() > maxRequests) {
            log.warn("速率限制触发: client={}, path={}, count={}/{}",
                    clientKey, uri, info.count.get(), maxRequests);

            // 计算剩余时间并设置Retry-After头
            long remainingTime = securityProperties.getRateLimit().getWindowSizeMs() -
                    (System.currentTimeMillis() - info.windowStartTime);
            long retryAfterSeconds = Math.max(1, remainingTime / 1000);

            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            throw new BusinessException(ErrorCode.RATE_LIMIT_EXCEEDED,
                    "请求过于频繁，请在" + retryAfterSeconds + "秒后重试");
        }

        return true;
    }

    /**
     * 获取客户端标识符
     *
     * @param request HTTP请求
     * @return 客户端标识符
     */
    private String getClientIdentifier(HttpServletRequest request) {
        // 尝试从请求属性中获取用户ID
        Object userIdObj = request.getAttribute("userId");
        String userId = null;
        if (userIdObj != null) {
            userId = userIdObj.toString(); // 将Object转换为String
        }

        // 如果用户ID存在且不为空，则返回用户ID作为客户端标识符
        if (userId != null && !userId.isEmpty()) {
            return "user:" + userId;
        }

        // 尝试从X-Forwarded-For头中获取IP地址
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isEmpty()) {
            return "ip:" + forwardedFor.split(",")[0].trim();
        }
        // 如果X-Forwarded-For头不存在或为空，则使用远程地址作为客户端标识符
        String remoteAddr = request.getRemoteAddr();
        return "ip:" + remoteAddr;
    }

    /**
     * 获取该路径的最大请求次数
     *
     * @param uri 请求的URI
     * @return 最大请求次数
     */
    private int getMaxRequestsForPath(String uri) {
        if (uri.contains("/manus/")) {
            return securityProperties.getRateLimit().getManusMaxRequests();
        } else if (uri.contains("/love_app/")) {
            return securityProperties.getRateLimit().getLoveAppMaxRequests();
        }
        return securityProperties.getRateLimit().getLoveAppMaxRequests();
    }
}
