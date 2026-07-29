package com.nylg.zziiaiagent.config;

import com.nylg.zziiaiagent.interceptor.AuthInterceptor;
import com.nylg.zziiaiagent.interceptor.RateLimitInterceptor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Resource
    private AuthInterceptor authInterceptor;

    @Resource
    private RateLimitInterceptor rateLimitInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 仅拦截 /ai/**；login/register 不在该路径下，exclude 仅为显式文档说明
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/ai/**")
                .order(0);

        // order 1：限流依赖 Auth 写入的 userId（strategy=user/combination）
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/ai/love_app/**", "/ai/manus/**")
                .order(1);
    }
}
