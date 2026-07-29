package com.nylg.zziiaiagent.config;

import com.nylg.zziiaiagent.advisor.ContentFilterAdvisor;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 安全配置属性类
 */
@Data
@Component
@ConfigurationProperties(prefix = "security")
public class SecurityProperties {

    //提示词注入防护配置
    private PromptInjection promptInjection = new PromptInjection();
    //限流配置
    private RateLimit rateLimit = new RateLimit();
    //违禁词过滤配置
    private ContentFilter contentFilter = new ContentFilter();
    /**
     * 提示词注入防护配置
     */
    @Data
    public static class PromptInjection {
        //是否启用提示词注入防护
        private boolean enabled = true;
        //防护模式，可选值：strict, moderate, strict
        private String mode = "moderate";
        //自定义关键词
        private String[] customKeywords = {};
    }

    /**
     * 限流配置
     */
    @Data
    public static class RateLimit {
        //是否启用限流
        private boolean enabled = true;
        //窗口大小，单位毫秒
        private long windowSizeMs = 60000L;
        //LoveApp的请求限制
        private int loveAppMaxRequests = 30;
        //Manus的请求限制
        private int manusMaxRequests = 10;
        //限流策略，可选值：ip, user
        private String strategy = "ip";
    }
    /**
     * 违禁词过滤配置
     */
    @Data
    public static class ContentFilter {
        //是否启用违禁词过滤
        private boolean enabled = true;
        //自定义违禁词列表
        private String[] customWords = {};
    }
}
