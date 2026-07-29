package com.nylg.zziiaiagent.tools;

import cn.hutool.core.io.FileUtil;
import com.github.rholder.retry.RetryException;
import com.github.rholder.retry.RetryerBuilder;
import com.github.rholder.retry.StopStrategies;
import com.github.rholder.retry.WaitStrategies;
import com.nylg.zziiaiagent.constant.FileConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

@Slf4j
public class FileOperationTool {

    private static final int MAX_RETRY_ATTEMPTS = 3;
    private static final long INITIAL_WAIT_TIME_MS = 500;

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
        String filePath = FILE_DIR + "/" + fileName;

        log.info("读取文件: {}", filePath);

        Callable<String> readCallable = () -> {
            try {
                String content = FileUtil.readUtf8String(filePath);
                log.info("文件读取成功: {}", filePath);
                return content;
            } catch (Exception e) {
                throw new IOException("读取文件失败: " + e.getMessage(), e);
            }
        };

        try {
            String content = RetryerBuilder.<String>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfExceptionOfType(IOException.class)
                    .build()
                    .call(readCallable);

            return "文件读取成功：\n" + content;

        } catch (RetryException e) {
            log.error("文件读取失败，已达到最大重试次数: {}", filePath, e);
            Throwable lastCause = e.getCause() != null ? e.getCause() : e;
            return "...错误：" + lastCause.getMessage();
        } catch (Exception e) {
            log.error("文件读取异常: {}", filePath, e);
            return "读取文件失败：" + e.getMessage();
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

        String filePath = FILE_DIR + "/" + fileName;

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
            String result = RetryerBuilder.<String>newBuilder()
                    .withStopStrategy(StopStrategies.stopAfterAttempt(MAX_RETRY_ATTEMPTS))
                    .withWaitStrategy(WaitStrategies.exponentialWait(INITIAL_WAIT_TIME_MS, TimeUnit.MILLISECONDS))
                    .retryIfExceptionOfType(IOException.class)
                    .build()
                    .call(writeCallable);

            return result;

        } catch (RetryException e) {
            log.error("文件写入失败，已达到最大重试次数: {}", filePath, e);
            Throwable lastCause = e.getCause() != null ? e.getCause() : e;
            return "...错误：" + lastCause.getMessage();
        } catch (Exception e) {
            log.error("文件写入异常: {}", filePath, e);
            return "写入文件失败：" + e.getMessage();
        }
    }
}
