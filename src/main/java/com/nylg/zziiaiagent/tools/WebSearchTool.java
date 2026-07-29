package com.nylg.zziiaiagent.tools;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
public class WebSearchTool {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long INITIAL_WAIT_TIME_MS = 2000;

    private static final String SEARCH_API_URL = "https://www.searchapi.io/api/v1/search";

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
    public String searchWeb(
            @ToolParam(description = "搜索查询关键词") String query) {

        log.info("开始搜索: {}", query);

        Callable<String> searchCallable = () -> {
            Map<String, Object> paramMap = new HashMap<>();
            paramMap.put("q", query);
            paramMap.put("api_key", apiKey);
            paramMap.put("engine", "baidu");

            String response = HttpUtil.get(SEARCH_API_URL, paramMap);

            JSONObject jsonObject = JSONUtil.parseObj(response);
            JSONArray organicResults = jsonObject.getJSONArray("organic_results");

            if (organicResults == null || organicResults.isEmpty()) {
                throw new RuntimeException("未找到相关搜索结果");
            }

            List<Object> objects = organicResults.subList(0, Math.min(5, organicResults.size()));

            String result = objects.stream().map(obj -> {
                JSONObject tmpJSONObject = (JSONObject) obj;
                return tmpJSONObject.toString();
            }).collect(Collectors.joining("\n"));

            return result;
        };

        try {
            String result = RetryerBuilder.<String>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfException()
                    .retryIfResult(r -> r == null || r.isEmpty())
                    .build()
                    .call(searchCallable);

            log.info("搜索成功，关键词: {}", query);
            return result;

        } catch (RetryException e) {
            log.error("搜索失败，已达到最大重试次数: {}", query, e);
            return "搜索失败：已达到最大重试次数（" + MAX_RETRY_ATTEMPTS + "次）。错误：" + e.getMessage();
        } catch (Exception e) {
            log.error("搜索异常: {}", query, e);
            return "搜索失败：" + e.getMessage();
        }
    }
}
