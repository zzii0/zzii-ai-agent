package com.nylg.zziiaiagent.tools;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.rholder.retry.RetryException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

@Slf4j
public class WebSearchTool {

    private static final int MAX_RETRY_ATTEMPTS = ToolRetryHelper.DEFAULT_MAX_ATTEMPTS;
    private static final long INITIAL_WAIT_TIME_MS = 2000;
    private static final int TIMEOUT_MS = 15000;
    private static final int MAX_QUERY_LENGTH = 200;
    private static final String SEARCH_API_URL = "https://www.searchapi.io/api/v1/search";
    private static final String OP = "搜索";

    private final String apiKey;

    public WebSearchTool(String apiKey) {
        this.apiKey = apiKey;
    }

    @Tool(description = """
            从百度搜索引擎搜索信息。
            当需要获取实时信息、新闻、或者网络上公开的知识时使用此工具。
            
            注意：
            - 提供简洁明确的搜索关键词
            - 返回前5条最相关的搜索结果
            - 如果搜索失败会自动重试最多3次
            - 适用于查找事实性信息、最新动态等
            
            示例用法：
            searchWeb(query="Java 21新特性")
            searchWeb(query="Spring AI框架介绍")
            """)
    public String searchWeb(@ToolParam(description = "搜索查询关键词") String query) {
        if (query == null || query.isBlank()) {
            return ToolResultHelper.blankParam(OP, "查询关键词");
        }
        String trimmedQuery = query.trim();
        if (trimmedQuery.length() > MAX_QUERY_LENGTH) {
            return ToolResultHelper.failure(OP, "查询关键词过长（最多 " + MAX_QUERY_LENGTH + " 字符）");
        }

        log.info("开始搜索: {}", trimmedQuery);

        Callable<String> searchCallable = () -> {
            Map<String, Object> paramMap = new HashMap<>();
            paramMap.put("q", trimmedQuery);
            paramMap.put("api_key", apiKey);
            paramMap.put("engine", "baidu");

            String response = HttpUtil.get(SEARCH_API_URL, paramMap, TIMEOUT_MS);
            JSONObject jsonObject = JSONUtil.parseObj(response);
            JSONArray organicResults = jsonObject.getJSONArray("organic_results");

            // 空结果是合法业务结果，不抛异常以免触发无意义重试消耗配额
            if (organicResults == null || organicResults.isEmpty()) {
                return "未找到与「" + trimmedQuery + "」相关的搜索结果";
            }

            List<Object> objects = organicResults.subList(0, Math.min(5, organicResults.size()));
            return objects.stream()
                    .map(obj -> ((JSONObject) obj).toString())
                    .collect(Collectors.joining("\n"));
        };

        try {
            String result = ToolRetryHelper.callWithExceptionRetry(
                    searchCallable,
                    MAX_RETRY_ATTEMPTS,
                    INITIAL_WAIT_TIME_MS,
                    r -> r == null || r.isEmpty()
            );
            log.info("搜索成功，关键词: {}", trimmedQuery);
            return result;
        } catch (RetryException e) {
            log.error("搜索失败，已达到最大重试次数: {}", trimmedQuery, e);
            return ToolResultHelper.retryExhausted(OP, MAX_RETRY_ATTEMPTS, e);
        } catch (Exception e) {
            log.error("搜索异常: {}", trimmedQuery, e);
            return ToolResultHelper.failure(OP, e);
        }
    }
}
