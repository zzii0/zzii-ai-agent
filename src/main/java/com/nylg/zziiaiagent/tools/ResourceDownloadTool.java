package com.nylg.zziiaiagent.tools;

import cn.hutool.core.io.FileUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;
import com.nylg.zziiaiagent.constant.FileConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

@Slf4j
public class ResourceDownloadTool {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final int TIMEOUT_MS = 30000;
    private static final long INITIAL_WAIT_TIME_MS = 3000;
    private static final long MIN_FILE_SIZE = 1024; // 最小文件大小1KB
    @Tool(description = """
            从指定URL下载资源（图片、文档等）。
            当需要保存网络资源到本地时使用此工具。
            
            注意：
            - 必须提供完整的URL地址
            - 文件名应包含扩展名（如 .jpg, .png, .pdf）
            - 下载成功后会返回文件的完整路径
            - 如果下载失败，会自动重试最多3次，每次重试间隔递增（指数退避）
            - 支持常见图片格式（JPG、PNG、GIF、WebP）和文档格式（PDF）
            - 会自动验证下载的文件完整性
            
            示例用法：
            downloadResource(url="https://example.com/cat.jpg", fileName="cat.jpg")
            downloadResource(url="https://example.com/document.pdf", fileName="document.pdf")
            """)
    public String downloadResource(
            @ToolParam(description = "资源的完整URL地址") String url,
            @ToolParam(description = "保存的文件名（包含扩展名），例如：cat.jpg") String fileName) {

        String fileDir = FileConstant.FILE_SAVE_DIR + "/download";
        String filePath = fileDir + "/" + fileName;

        log.info("开始下载资源: URL={}, 文件名={}", url, fileName);

        Callable<String> downloadCallable = () -> {
            HttpResponse response = null;
            InputStream inputStream = null;
            FileOutputStream outputStream = null;

            try {
                FileUtil.mkdir(fileDir);

                // 执行HTTP请求
                response = HttpUtil.createGet(url)
                        .timeout(TIMEOUT_MS)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                        .header("Accept", "image/jpeg,image/png,image/*;q=0.8")
                        .header("Connection", "keep-alive")
                        .execute();

                // 检查响应状态码
                if (response.getStatus() != 200) {
                    throw new RuntimeException("HTTP请求失败，状态码: " + response.getStatus());
                }

                // 获取输入流
                inputStream = response.bodyStream();
                if (inputStream == null) {
                    throw new RuntimeException("无法获取响应流");
                }

                // 写入文件
                File outputFile = new File(filePath);
                outputStream = new FileOutputStream(outputFile);

                byte[] buffer = new byte[8192];
                int bytesRead;
                long totalBytes = 0;

                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    totalBytes += bytesRead;
                }

                outputStream.flush();

                // 验证下载的文件
                if (!outputFile.exists()) {
                    throw new RuntimeException("文件下载后不存在");
                }

                long fileSize = outputFile.length();
                if (fileSize == 0) {
                    throw new RuntimeException("文件下载完成但验证失败，文件大小为0");
                }

                if (fileSize < MIN_FILE_SIZE) {
                    log.warn("下载的文件过小，可能不完整: {}, 大小: {} bytes", filePath, fileSize);
                }

                log.info("资源下载成功: {}, 文件大小: {} bytes", filePath, fileSize);
                return "资源下载成功！文件路径：" + filePath + "，文件大小：" + fileSize + " bytes";

            } catch (Exception e) {
                // 清理可能存在的损坏文件
                try {
                    if (outputStream != null) {
                        outputStream.close();
                    }
                    File tempFile = new File(filePath);
                    if (tempFile.exists()) {
                        tempFile.delete();
                        log.debug("已删除损坏的临时文件: {}", filePath);
                    }
                } catch (Exception cleanupEx) {
                    log.debug("清理临时文件时出错: {}", cleanupEx.getMessage());
                }

                throw new RuntimeException("下载失败: " + e.getMessage(), e);
            } finally {
                // 确保资源被正确关闭
                try {
                    if (outputStream != null) {
                        outputStream.close();
                    }
                } catch (Exception e) {
                    log.debug("关闭输出流时出错: {}", e.getMessage());
                }
                try {
                    if (inputStream != null) {
                        inputStream.close();
                    }
                } catch (Exception e) {
                    log.debug("关闭输入流时出错: {}", e.getMessage());
                }
                if (response != null) {
                    response.close();
                }
            }
        };

        try {
            String result = RetryerBuilder.<String>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfException()
                    .retryIfResult(r -> r.contains("警告"))
                    .build()
                    .call(downloadCallable);

            log.info("资源下载最终成功: URL={}", url);
            return result;

        } catch (RetryException e) {
            log.error("资源下载最终失败，已重试 {} 次: URL={}", MAX_RETRY_ATTEMPTS, url, e);
            return "下载失败：网络连接问题。已重试" + MAX_RETRY_ATTEMPTS + "次仍失败。建议：1) 检查网络连接 2) 尝试其他图片URL 3) 使用searchWeb搜索替代图片。错误：" + e.getMessage();
        } catch (Exception e) {
            log.error("资源下载异常: URL={}, 错误: {}", url, e.getMessage(), e);
            return "下载失败：" + e.getMessage() + "。URL: " + url;
        }
    }
}
