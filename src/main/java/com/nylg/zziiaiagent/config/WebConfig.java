package com.nylg.zziiaiagent.config;

import com.nylg.zziiaiagent.interceptor.AuthInterceptor;
import com.nylg.zziiaiagent.interceptor.RateLimitInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    // 认证拦截器
    @Resource
    private AuthInterceptor authInterceptor;

    // 限流拦截器
    @Resource
    private RateLimitInterceptor rateLimitInterceptor;
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/ai/**")
                .excludePathPatterns(
                        "/auth/login",
                        "/auth/register"
                );
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/ai/love_app/**", "/ai/manus/**")
                .order(1);
    }
}
