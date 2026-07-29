package com.nylg.zziiaiagent.agent.prompt;

import cn.hutool.core.util.StrUtil;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

/**
 * 加载并缓存 zziiManus 的系统提示词与下一步提示词。
 * 使用 Spring AI PromptTemplate 从 classpath 资源文件读取，启动时渲染一次供所有 Agent 实例复用。
 */
@Service
@Slf4j
@Getter
public class ManusPromptProvider {

    @Value("classpath:prompts/zziiManus-system-prompt.txt")
    private Resource systemPromptResource;

    @Value("classpath:prompts/zziiManus-next-step-prompt.txt")
    private Resource nextStepPromptResource;

    private String systemPrompt;
    private String nextStepPrompt;

    @PostConstruct
    void loadPrompts() {
        this.systemPrompt = new PromptTemplate(systemPromptResource).render();
        if(StrUtil.isBlank(systemPrompt)){
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND_ERROR, "系统提示词文件为空");
        }
        this.nextStepPrompt = new PromptTemplate(nextStepPromptResource).render();
        if(StrUtil.isBlank(nextStepPrompt)){
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND_ERROR, "下一步提示词文件为空");
        }
        log.info("zziiManus 提示词加载完成（system: {} 字符, nextStep: {} 字符）",
                systemPrompt.length(), nextStepPrompt.length());
    }
}
