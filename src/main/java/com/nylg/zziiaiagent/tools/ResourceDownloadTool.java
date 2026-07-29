package com.nylg.zziiaiagent.tools;

import cn.hutool.core.io.FileUtil;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import com.github.rholder.retry.RetryException;
import com.nylg.zziiaiagent.constant.FileConstant;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.util.SafePathUtil;
import com.nylg.zziiaiagent.util.UrlSafetyUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;

@Slf4j
public class ResourceDownloadTool {

    private static final int MAX_RETRY_ATTEMPTS = ToolRetryHelper.DEFAULT_MAX_ATTEMPTS;
    private static final int TIMEOUT_MS = 30000;
    private static final long INITIAL_WAIT_TIME_MS = 3000;
    private static final long MIN_FILE_SIZE = 1024;
    private static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    private static final String OP = "下载";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".jpg", ".jpeg", ".png", ".gif", ".webp", ".pdf"
    );
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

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

        String urlError = UrlSafetyUtil.validatePublicHttpUrl(url);
        if (urlError != null) {
            return ToolResultHelper.failure(OP, urlError);
        }
        if (fileName == null || fileName.isBlank()) {
            return ToolResultHelper.blankParam(OP, "文件名");
        }
        String trimmedName = fileName.trim();
        if (!hasAllowedExtension(trimmedName)) {
            return ToolResultHelper.failure(OP, "仅允许下载图片或 PDF（扩展名：" + ALLOWED_EXTENSIONS + "）");
        }

        String fileDir = FileConstant.FILE_SAVE_DIR + "/download";
        final Path safePath;
        try {
            safePath = SafePathUtil.resolveUnder(fileDir, trimmedName);
        } catch (BusinessException e) {
            return ToolResultHelper.failure(OP, e.getMessage());
        }
        String filePath = safePath.toString();

        log.info("开始下载资源: fileName={}", trimmedName);

        Callable<String> downloadCallable = () -> downloadOnce(url.trim(), fileDir, safePath, filePath);

        try {
            String result = ToolRetryHelper.callWithExceptionRetry(
                    downloadCallable, MAX_RETRY_ATTEMPTS, INITIAL_WAIT_TIME_MS);
            log.info("资源下载最终成功: fileName={}", trimmedName);
            return result;
        } catch (RetryException e) {
            log.error("资源下载最终失败，已重试 {} 次: fileName={}", MAX_RETRY_ATTEMPTS, trimmedName, e);
            return ToolResultHelper.failure(OP,
                    "网络连接问题。已重试" + MAX_RETRY_ATTEMPTS
                            + "次仍失败。建议：1) 检查网络连接 2) 尝试其他图片URL 3) 使用searchWeb搜索替代图片。错误："
                            + ToolRetryHelper.lastCauseMessage(e));
        } catch (Exception e) {
            log.error("资源下载异常: fileName={}, 错误: {}", trimmedName, e.getMessage(), e);
            return ToolResultHelper.failure(OP, e.getMessage());
        }
    }

    private boolean hasAllowedExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        if (dot < 0) {
            return false;
        }
        return ALLOWED_EXTENSIONS.contains(lower.substring(dot));
    }

    private String downloadOnce(String startUrl, String fileDir, Path safePath, String filePath) {
        String currentUrl = startUrl;
        HttpResponse response = null;
        try {
            FileUtil.mkdir(fileDir);

            for (int hop = 0; hop <= UrlSafetyUtil.maxRedirects(); hop++) {
                String freshCheck = UrlSafetyUtil.revalidateJustBeforeConnect(currentUrl);
                if (freshCheck != null) {
                    throw new RuntimeException(freshCheck);
                }
                response = HttpUtil.createGet(currentUrl)
                        .timeout(TIMEOUT_MS)
                        .setFollowRedirects(false)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "image/jpeg,image/png,image/*,application/pdf;q=0.9,*/*;q=0.5")
                        .header("Connection", "keep-alive")
                        .execute();

                int status = response.getStatus();
                if (UrlSafetyUtil.isRedirectStatus(status)) {
                    String location = response.header("Location");
                    response.close();
                    response = null;
                    String[] errorOut = new String[1];
                    String next = UrlSafetyUtil.resolveSafeRedirect(currentUrl, location, errorOut);
                    if (next == null) {
                        throw new RuntimeException(errorOut[0] != null ? errorOut[0] : "不安全的重定向");
                    }
                    currentUrl = next;
                    continue;
                }

                if (status != 200) {
                    throw new RuntimeException("HTTP请求失败，状态码: " + status);
                }

                try (InputStream inputStream = response.bodyStream();
                     FileOutputStream outputStream = new FileOutputStream(safePath.toFile())) {
                    if (inputStream == null) {
                        throw new RuntimeException("无法获取响应流");
                    }

                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    long totalBytes = 0;
                    while ((bytesRead = inputStream.read(buffer)) != -1) {
                        totalBytes += bytesRead;
                        if (totalBytes > MAX_FILE_SIZE) {
                            throw new RuntimeException("文件超过最大限制（20MB），已中止下载");
                        }
                        outputStream.write(buffer, 0, bytesRead);
                    }
                    outputStream.flush();
                }

                File outputFile = safePath.toFile();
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
            }
            throw new RuntimeException("重定向次数过多");
        } catch (Exception e) {
            cleanupPartialFile(safePath, filePath);
            throw new RuntimeException("下载失败: " + e.getMessage(), e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }

    private void cleanupPartialFile(Path safePath, String filePath) {
        try {
            File tempFile = safePath.toFile();
            if (tempFile.exists() && tempFile.delete()) {
                log.debug("已删除损坏的临时文件: {}", filePath);
            }
        } catch (Exception cleanupEx) {
            log.debug("清理临时文件时出错: {}", cleanupEx.getMessage());
        }
    }
}
