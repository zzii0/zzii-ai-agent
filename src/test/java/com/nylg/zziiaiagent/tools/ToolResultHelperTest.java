package com.nylg.zziiaiagent.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ToolResultHelperTest {

    @Test
    void failure_formatsConsistently() {
        assertEquals("搜索失败：查询关键词不能为空", ToolResultHelper.blankParam("搜索", "查询关键词"));
        assertEquals("抓取失败：URL 不能为空", ToolResultHelper.failure("抓取", "URL 不能为空"));
        assertTrue(ToolResultHelper.retryExhausted("下载", 3, new RuntimeException("timeout"))
                .startsWith("下载失败：已达到最大重试次数（3次）"));
    }
}
