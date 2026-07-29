package com.nylg.zziiaiagent.tools;

import com.github.rholder.retry.RetryException;
import com.nylg.zziiaiagent.util.UrlSafetyUtil;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.util.concurrent.Callable;

@Slf4j
public class WebScrapingTool {

    private static final int MAX_RETRY_ATTEMPTS = ToolRetryHelper.DEFAULT_MAX_ATTEMPTS;
    private static final long INITIAL_WAIT_TIME_MS = 2000;
    private static final int TIMEOUT_MS = 10000;
    private static final int MAX_TEXT_CHARS = 50_000;
    private static final String OP = "抓取";
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    @Tool(description = """
            抓取网页文本内容。
            当需要获取特定网页的详细信息或文章正文时使用此工具。
            
            注意：
            - 提供完整的URL地址（包含http://或https://）
            - 返回页面提取后的纯文本（已截断过长内容）
            - 如果抓取失败会自动重试最多3次
            - 适用于提取网页详细信息
            
            示例用法：
            scrapeWebPage(url="https://example.com/article")
            scrapeWebPage(url="https://docs.spring.io/spring-ai/reference/")
            """)
    public String scrapeWebPage(@ToolParam(description = "要抓取的网页URL") String url) {
        String urlError = UrlSafetyUtil.validatePublicHttpUrl(url);
        if (urlError != null) {
            return ToolResultHelper.failure(OP, urlError);
        }

        log.info("开始抓取网页: {}", url);

        Callable<String> scrapeCallable = () -> fetchTextWithSafeRedirects(url.trim());

        try {
            String text = ToolRetryHelper.callWithIoRetry(scrapeCallable, MAX_RETRY_ATTEMPTS, INITIAL_WAIT_TIME_MS);
            log.info("网页抓取成功: {}", url);
            return text;
        } catch (RetryException e) {
            log.error("网页抓取失败，已达到最大重试次数: {}", url, e);
            return ToolResultHelper.retryExhausted(OP, MAX_RETRY_ATTEMPTS, e);
        } catch (Exception e) {
            log.error("网页抓取异常: {}", url, e);
            return ToolResultHelper.failure(OP, e);
        }
    }

    /**
     * 手动跟随重定向，并对每一跳做 SSRF 校验。
     */
    private String fetchTextWithSafeRedirects(String startUrl) throws IOException {
        String currentUrl = startUrl;
        for (int hop = 0; hop <= UrlSafetyUtil.maxRedirects(); hop++) {
            String freshCheck = UrlSafetyUtil.revalidateJustBeforeConnect(currentUrl);
            if (freshCheck != null) {
                throw new IOException(freshCheck);
            }
            Connection.Response response = Jsoup.connect(currentUrl)
                    .timeout(TIMEOUT_MS)
                    .userAgent(USER_AGENT)
                    .followRedirects(false)
                    .maxBodySize(2 * 1024 * 1024)
                    .ignoreHttpErrors(true)
                    .execute();

            int status = response.statusCode();
            if (UrlSafetyUtil.isRedirectStatus(status)) {
                String[] errorOut = new String[1];
                String next = UrlSafetyUtil.resolveSafeRedirect(currentUrl, response.header("Location"), errorOut);
                if (next == null) {
                    throw new IOException(errorOut[0] != null ? errorOut[0] : "不安全的重定向");
                }
                currentUrl = next;
                continue;
            }

            if (status < 200 || status >= 300) {
                throw new IOException("HTTP请求失败，状态码: " + status);
            }

            Document doc = response.parse();
            if (doc.body() == null) {
                throw new IOException("无法获取页面内容");
            }
            String text = doc.body().text();
            if (text.length() > MAX_TEXT_CHARS) {
                text = text.substring(0, MAX_TEXT_CHARS) + "\n\n[内容已截断]";
            }
            return text;
        }
        throw new IOException("重定向次数过多");
    }
}
