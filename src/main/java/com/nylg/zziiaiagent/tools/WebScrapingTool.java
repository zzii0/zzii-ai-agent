package com.nylg.zziiaiagent.tools;

import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

@Slf4j
public class WebScrapingTool {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long INITIAL_WAIT_TIME_MS = 2000;
    private static final int TIMEOUT_MS = 10000;

    @Tool(description = """
            抓取网页内容。
            当需要获取特定网页的详细信息、文章内容或页面结构时使用此工具。
            
            注意：
            - 提供完整的URL地址（包含http://或https://）
            - 返回页面的HTML内容
            - 如果抓取失败会自动重试最多3次
            - 适用于提取网页详细信息、分析页面结构等
            
            示例用法：
            scrapeWebPage(url="https://example.com/article")
            scrapeWebPage(url="https://docs.spring.io/spring-ai/reference/")
            """)
    public String scrapeWebPage(@ToolParam(description = "要抓取的网页URL") String url) {

        log.info("开始抓取网页: {}", url);

        Callable<String> scrapeCallable = () -> {
            try {
                Document doc = Jsoup.connect(url)
                        .timeout(TIMEOUT_MS)
                        .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                        .followRedirects(true)
                        .get();

                if (doc == null || doc.body() == null) {
                    throw new IOException("无法获取页面内容");
                }

                return doc.html();
            } catch (IOException e) {
                throw new RuntimeException("抓取网页失败: " + e.getMessage(), e);
            }
        };

        try {
            String html = RetryerBuilder.<String>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfExceptionOfType(IOException.class)
                    .retryIfExceptionOfType(RuntimeException.class)
                    .build()
                    .call(scrapeCallable);

            log.info("网页抓取成功: {}", url);
            return html;

        } catch (RetryException e) {
            log.error("网页抓取失败，已达到最大重试次数: {}", url, e);
            return "抓取失败：已达到最大重试次数（" + MAX_RETRY_ATTEMPTS + "次）。URL: " + url + "。错误：" + e.getMessage();
        } catch (Exception e) {
            log.error("网页抓取异常: {}", url, e);
            return "抓取失败：" + e.getMessage();
        }
    }
}
