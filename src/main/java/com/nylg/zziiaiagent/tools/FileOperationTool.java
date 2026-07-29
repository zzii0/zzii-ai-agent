package com.nylg.zziiaiagent.tools;

import cn.hutool.core.io.FileUtil;
import com.github.rholder.retry.RetryException;
import com.nylg.zziiaiagent.constant.FileConstant;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.util.SafePathUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@Slf4j
public class FileOperationTool {

    private static final int MAX_RETRY_ATTEMPTS = ToolRetryHelper.DEFAULT_MAX_ATTEMPTS;
    private static final long INITIAL_WAIT_TIME_MS = 500;
    private static final int MAX_READ_CHARS = 512 * 1024;
    private static final int MAX_WRITE_CHARS = 512 * 1024;

    private final String FILE_DIR = FileConstant.FILE_SAVE_DIR + "/file";

    @Tool(description = """
            读取文件内容。
            当需要查看已保存文件的文本内容时使用此工具。
            
            注意：
            - 只提供文件名，不需要路径
            - 文件应该位于系统的文件目录中
            - 支持读取UTF-8编码的文本文件
            - 如果读取失败会自动重试最多3次
            
            示例用法：
            readFile(fileName="notes.txt")
            readFile(fileName="report.md")
            """)
    public String readFile(@ToolParam(description = "要读取的文件名") String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return ToolResultHelper.blankParam("读取文件", "文件名");
        }

        final Path safePath;
        try {
            safePath = SafePathUtil.resolveUnder(FILE_DIR, fileName.trim());
        } catch (BusinessException e) {
            return ToolResultHelper.failure("读取文件", e.getMessage());
        }

        String filePath = safePath.toString();
        log.info("读取文件: {}", filePath);

        Callable<String> readCallable = () -> {
            try {
                if (!Files.exists(safePath)) {
                    throw new IOException("文件不存在: " + fileName);
                }
                byte[] bytes = Files.readAllBytes(safePath);
                String content = new String(bytes, StandardCharsets.UTF_8);
                int originalLength = content.length();
                if (originalLength > MAX_READ_CHARS) {
                    content = content.substring(0, MAX_READ_CHARS)
                            + "\n\n[内容已截断，原长度约 " + originalLength + " 字符]";
                }
                log.info("文件读取成功: {}", filePath);
                return content;
            } catch (Exception e) {
                throw new IOException("读取文件失败: " + e.getMessage(), e);
            }
        };

        try {
            // 文件不存在属于确定性错误，不重试以免浪费时间
            if (!Files.exists(safePath)) {
                return ToolResultHelper.failure("读取文件", "文件不存在: " + fileName);
            }
            String content = ToolRetryHelper.callWithIoRetry(readCallable, MAX_RETRY_ATTEMPTS, INITIAL_WAIT_TIME_MS);
            return "文件读取成功：\n" + content;
        } catch (RetryException e) {
            log.error("文件读取失败，已达到最大重试次数: {}", filePath, e);
            return ToolResultHelper.failure("读取文件", e);
        } catch (Exception e) {
            log.error("文件读取异常: {}", filePath, e);
            return ToolResultHelper.failure("读取文件", e);
        }
    }

    @Tool(description = """
            写入内容到文件。
            当需要保存文本内容到文件时使用此工具。
            
            注意：
            - 只提供文件名，不需要路径
            - 文件会自动保存到系统的文件目录中
            - 如果文件不存在会自动创建
            - 如果写入失败会自动重试最多3次
            - 支持保存纯文本、Markdown等格式
            
            示例用法：
            writeFile(fileName="notes.txt", content="这是笔记内容")
            writeFile(fileName="report.md", content="# 报告标题\\n\\n报告正文...")
            """)
    public String writeFile(
            @ToolParam(description = "要写入的文件名") String fileName,
            @ToolParam(description = "要写入的内容") String content) {

        if (fileName == null || fileName.isBlank()) {
            return ToolResultHelper.blankParam("写入文件", "文件名");
        }
        if (content == null) {
            return ToolResultHelper.failure("写入文件", "内容不能为 null");
        }
        if (content.length() > MAX_WRITE_CHARS) {
            return ToolResultHelper.failure("写入文件", "内容超过最大限制（" + MAX_WRITE_CHARS + " 字符）");
        }

        final Path safePath;
        try {
            safePath = SafePathUtil.resolveUnder(FILE_DIR, fileName.trim());
        } catch (BusinessException e) {
            return ToolResultHelper.failure("写入文件", e.getMessage());
        }

        String filePath = safePath.toString();
        log.info("写入文件: {}", filePath);

        Callable<String> writeCallable = () -> {
            try {
                FileUtil.mkdir(FILE_DIR);
                FileUtil.writeUtf8String(content, filePath);
                log.info("文件写入成功: {}", filePath);
                return "文件写入成功：" + filePath;
            } catch (Exception e) {
                throw new IOException("写入文件失败: " + e.getMessage(), e);
            }
        };

        try {
            return ToolRetryHelper.callWithIoRetry(writeCallable, MAX_RETRY_ATTEMPTS, INITIAL_WAIT_TIME_MS);
        } catch (RetryException e) {
            log.error("文件写入失败，已达到最大重试次数: {}", filePath, e);
            return ToolResultHelper.failure("写入文件", e);
        } catch (Exception e) {
            log.error("文件写入异常: {}", filePath, e);
            return ToolResultHelper.failure("写入文件", e);
        }
    }
}
