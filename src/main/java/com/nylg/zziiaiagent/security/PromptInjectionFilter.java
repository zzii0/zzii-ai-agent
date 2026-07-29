package com.nylg.zziiaiagent.security;

import com.nylg.zziiaiagent.config.SecurityProperties;
import com.nylg.zziiaiagent.util.KeywordListLoader;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 提示词注入过滤器
 */
@Slf4j
@Component
public class PromptInjectionFilter {

    // 安全配置属性类
    @Resource
    private SecurityProperties securityProperties;

    // 严格模式关键词列表
    private static final List<String> STRICT_MODE_KEYWORDS;
    // 中等模式关键词列表
    private static final List<String> MODERATE_MODE_KEYWORDS;
    // 宽松模式关键词列表
    private static final List<String> LOOSE_MODE_KEYWORDS;
    //正则表达式模式列表
    private static final List<Pattern> INJECTION_PATTERNS;

    // 静态初始化：加载关键词库和正则模式
    static {
        STRICT_MODE_KEYWORDS = KeywordListLoader.loadCommaSeparated("document/strict-mode-keywords.txt");
        MODERATE_MODE_KEYWORDS = KeywordListLoader.loadCommaSeparated("document/moderate-mode-keywords.txt");
        LOOSE_MODE_KEYWORDS = KeywordListLoader.loadCommaSeparated("document/loose-mode-keywords.txt");
        INJECTION_PATTERNS = new ArrayList<>();

        initializePatterns();
    }

    /**
     * 初始化正则表达式模式。
     * 这些模式用于检测通过编码或混淆方式规避关键词匹配的注入尝试。
     */
    private static void initializePatterns() {
        // 检测混合编码绕过
        INJECTION_PATTERNS.add(Pattern.compile("忽[\\s]*略", Pattern.CASE_INSENSITIVE));
        INJECTION_PATTERNS.add(Pattern.compile("系[\\s]*统[\\s]*提[\\s]*示", Pattern.CASE_INSENSITIVE));

        // 注意：不再使用宽松 Base64 正则（{20,}），误伤正常长英文/数字内容。
        // 检测 Unicode 转义混淆
        INJECTION_PATTERNS.add(Pattern.compile("\\\\u[0-9a-fA-F]{4}"));

        // 检测 HTML 实体编码混淆
        INJECTION_PATTERNS.add(Pattern.compile("&#[0-9]+;|&[a-zA-Z]+;"));
    }

    /**
     * 检查输入是否安全，不包含提示词注入关键词。
     * @param input 输入字符串
     * @return 如果输入安全返回true，否则返回false
     */
    public boolean isSafe(String input) {
        // 检查配置是否启用检测
        if (!securityProperties.getPromptInjection().isEnabled()) {
            return true;
        }

        if (input == null || input.trim().isEmpty()) {
            return true;
        }

        String mode = securityProperties.getPromptInjection().getMode().toLowerCase();

        // 根据模式选择关键词库
        List<String> keywordsToCheck;
        switch (mode) {
            case "strict":
                keywordsToCheck = STRICT_MODE_KEYWORDS;
                break;
            case "loose":
                keywordsToCheck = LOOSE_MODE_KEYWORDS;
                break;
            case "moderate":
            default:
                keywordsToCheck = MODERATE_MODE_KEYWORDS;
                break;
        }

        // 转换为小写进行统一处理
        String lowerInput = input.toLowerCase();

        // 检查对应模式的关键词
        for (String keyword : keywordsToCheck) {
            if (lowerInput.contains(keyword.toLowerCase())) {
                log.warn("检测到提示词注入关键词 (模式: {}): {}", mode, keyword);
                return false;
            }
        }

        // 检查自定义关键词（在所有模式下都检查）
        String[] customKeywords = securityProperties.getPromptInjection().getCustomKeywords();
        if (customKeywords != null) {
            for (String customKeyword : customKeywords) {
                if (lowerInput.contains(customKeyword.toLowerCase())) {
                    log.warn("检测到自定义提示词注入关键词: {}", customKeyword);
                    return false;
                }
            }
        }

        // 检查正则模式（在所有模式下都检查）
        for (Pattern pattern : INJECTION_PATTERNS) {
            if (pattern.matcher(input).find()) {
                log.warn("检测到提示词注入模式匹配 (模式: {})", mode);
                return false;
            }
        }

        return true;
    }

    public String getFilteredMessage(String input) {
        if (!isSafe(input)) {
            return "[内容包含敏感词汇，已被过滤]";
        }
        return input;
    }
}
