package com.nylg.zziiimagesearchmcpserver.tools;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
public class ImageSearchTool {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long INITIAL_WAIT_TIME_MS = 2000;
    private static final int TIMEOUT_MS = 15000;

    private static final String API_KEY = "KXGIMuxjst4RaeznFm1OwZ3gij0LPDuX2X1Zu6q632xjKxIXc3gh9KYl";

    private static final String API_URL = "https://api.pexels.com/v1/search";

    @Tool(description = """
            从 Pexels 图片库搜索图片。
            当需要查找高质量免费图片时使用此工具。
            
            注意：
            - 提供简洁的图片描述关键词（英文效果更佳）
            - 返回多张相关图片的中等尺寸URL列表
            - 如果搜索失败会自动重试最多3次（指数退避策略）
            - 适用于寻找配图、背景图、示例图片等
            
            示例用法：
            searchImage(query="cat")
            searchImage(query="sunset beach")
            searchImage(query="technology office")
            """)
    public String searchImage(@ToolParam(description = "搜索查询关键词") String query) {
        log.info("开始搜索图片: {}", query);

        Callable<List<String>> searchCallable = () -> {
            Map<String, String> headers = new HashMap<>();
            headers.put("Authorization", API_KEY);

            Map<String, Object> params = new HashMap<>();
            params.put("query", query);
            params.put("per_page", 10);

            String response = HttpUtil.createGet(API_URL)
                    .timeout(TIMEOUT_MS)
                    .addHeaders(headers)
                    .form(params)
                    .execute()
                    .body();

            if (StrUtil.isBlank(response)) {
                throw new IOException("API 返回空响应");
            }

            JSONObject jsonObject = JSONUtil.parseObj(response);

            if (!jsonObject.containsKey("photos")) {
                throw new IOException("API 响应格式异常，缺少 photos 字段");
            }

            List<String> imageUrls = jsonObject.getJSONArray("photos")
                    .stream()
                    .map(photoObj -> (JSONObject) photoObj)
                    .map(photoObj -> photoObj.getJSONObject("src"))
                    .map(srcObj -> srcObj.getStr("medium"))
                    .filter(StrUtil::isNotBlank)
                    .collect(Collectors.toList());

            if (imageUrls.isEmpty()) {
                throw new IOException("未找到匹配的图片");
            }

            return imageUrls;
        };

        try {
            List<String> imageUrls = RetryerBuilder.<List<String>>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfExceptionOfType(IOException.class)
                    .retryIfException(result -> {
                        if (result instanceof Exception) {
                            Exception e = (Exception) result;
                            String message = e.getMessage();
                            return message != null && (
                                    message.contains("Connection reset") ||
                                            message.contains("SocketTimeout") ||
                                            message.contains("timed out") ||
                                            message.contains("429") ||
                                            message.contains("500") ||
                                            message.contains("502") ||
                                            message.contains("503")
                            );
                        }
                        return false;
                    })
                    .build()
                    .call(searchCallable);

            log.info("图片搜索成功，关键词: {}, 找到 {} 张图片", query, imageUrls.size());
            return String.join(",", imageUrls);

        } catch (RetryException e) {
            log.error("图片搜索失败，已达到最大重试次数: {}", query, e);
            Throwable lastCause = e.getCause() != null ? e.getCause() : e;
            return "图片搜索失败：已达到最大重试次数（" + MAX_RETRY_ATTEMPTS + "次）。关键词：" + query + "。错误：" + lastCause.getMessage();
        } catch (Exception e) {
            log.error("图片搜索异常: {}", query, e);
            return "图片搜索失败：" + e.getMessage();
        }
    }

}
