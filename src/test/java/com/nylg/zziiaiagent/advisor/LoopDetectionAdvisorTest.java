package com.nylg.zziiaiagent.advisor;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LoopDetectionAdvisor 循环检测测试类
 */
@SpringBootTest
@EnableAutoConfiguration
class LoopDetectionAdvisorTest {

    /**
     * 测试场景2：有2次重复（达到阈值），应检测到循环
     */
    @Test
    void testDuplicateThresholdMet_ShouldDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        String repeatedContent = "我正在搜索相关信息...";

        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage("我是系统提示词"));
        messages.add(new UserMessage("帮我找一些资料"));
        messages.add(new AssistantMessage(repeatedContent));
        messages.add(new UserMessage("继续"));
        messages.add(new AssistantMessage(repeatedContent)); // 第1次重复
        messages.add(new UserMessage("继续"));
        messages.add(new AssistantMessage(repeatedContent)); // 第2次重复（达到阈值）

        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);
        Prompt prompt1 = advisor.handleStuckStateByPrompt(prompt);
        System.out.println(prompt1);

        assertTrue(isStuck, "重复2次应该触发循环检测");
    }

    /**
     * 测试场景3：只有1次重复（未达到阈值），不应检测到循环
     */
    @Test
    void testDuplicateBelowThreshold_ShouldNotDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        String repeatedContent = "让我再想想...";

        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("帮我思考一个问题"));
        messages.add(new AssistantMessage(repeatedContent));
        messages.add(new UserMessage("然后呢"));
        messages.add(new AssistantMessage(repeatedContent)); // 只有1次重复

        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);

        assertFalse(isStuck, "只重复1次不应触发循环检测（阈值为2）");
    }

    /**
     * 测试场景4：消息列表为空，不应报错
     */
    @Test
    void testEmptyMessages_ShouldNotDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        List<Message> messages = new ArrayList<>();
        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);

        assertFalse(isStuck, "空消息列表不应触发循环检测");
    }

    /**
     * 测试场景5：只有用户消息，没有助手消息，不应检测到循环
     */
    @Test
    void testOnlyUserMessages_ShouldNotDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("问题1"));
        messages.add(new UserMessage("问题2"));
        messages.add(new UserMessage("问题3"));

        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);

        assertFalse(isStuck, "没有助手消息不应触发循环检测");
    }

    /**
     * 测试场景6：助手消息内容为空，不应检测到循环
     */
    @Test
    void testEmptyAssistantMessage_ShouldNotDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("你好"));
        messages.add(new AssistantMessage("")); // 空内容
        messages.add(new UserMessage("继续"));
        messages.add(new AssistantMessage("")); // 空内容

        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);

        assertFalse(isStuck, "空的助手消息不应触发循环检测");
    }

    /**
     * 测试场景7：多次重复（超过阈值），应检测到循环
     */
    @Test
    void testMultipleDuplicates_ShouldDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        String repeatedContent = "我无法完成这个任务...";

        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("帮我做一件事"));
        messages.add(new AssistantMessage(repeatedContent));
        messages.add(new UserMessage("重试"));
        messages.add(new AssistantMessage(repeatedContent)); // 第1次
        messages.add(new UserMessage("重试"));
        messages.add(new AssistantMessage(repeatedContent)); // 第2次
        messages.add(new UserMessage("重试"));
        messages.add(new AssistantMessage(repeatedContent)); // 第3次
        messages.add(new UserMessage("重试"));
        messages.add(new AssistantMessage(repeatedContent)); // 第4次

        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);

        assertTrue(isStuck, "重复4次应该触发循环检测");
    }

    /**
     * 测试场景8：相似但不同的内容，不应检测到循环
     */
    @Test
    void testSimilarButDifferentContent_ShouldNotDetectLoop() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("搜索图片"));
        messages.add(new AssistantMessage("我正在搜索第一张图片..."));
        messages.add(new UserMessage("继续"));
        messages.add(new AssistantMessage("我正在搜索第二张图片..."));
        messages.add(new UserMessage("继续"));
        messages.add(new AssistantMessage("我正在搜索第三张图片..."));

        Prompt prompt = new Prompt(messages);
        boolean isStuck = advisor.isStuckByPrompt(prompt);

        assertFalse(isStuck, "相似但不同的内容不应触发循环检测（基于字符串完全匹配）");
    }

    /**
     * 测试场景9：处理循环状态的方法不会抛出异常
     */
    @Test
    void testHandleStuckState_NoException() {
        LoopDetectionAdvisor advisor = new LoopDetectionAdvisor();

        List<Message> messages = new ArrayList<>();
        messages.add(new UserMessage("测试"));
        messages.add(new AssistantMessage("重复内容"));
        messages.add(new UserMessage("测试"));
        messages.add(new AssistantMessage("重复内容"));
        messages.add(new UserMessage("测试"));
        messages.add(new AssistantMessage("重复内容"));

        Prompt prompt = new Prompt(messages);

        // 这个方法只是记录日志，不应该抛出异常
        assertDoesNotThrow(() -> advisor.handleStuckStateByPrompt(prompt),
                "handleStuckState 方法不应抛出异常");
    }

}
