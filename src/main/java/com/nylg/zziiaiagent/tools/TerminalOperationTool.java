package com.nylg.zziiaiagent.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import com.nylg.zziiaiagent.constant.FileConstant;
import com.nylg.zziiaiagent.exception.BusinessException;
import com.nylg.zziiaiagent.util.SafePathUtil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 终端操作工具：仅允许白名单命令，带超时与输出上限。
 * type 仅可读沙箱目录内文件。
 */
@Slf4j
public class TerminalOperationTool {

    private static final long TIMEOUT_SECONDS = 15;
    private static final int MAX_OUTPUT_CHARS = 16_000;
    private static final Pattern TYPE_COMMAND =
            Pattern.compile("^type\\s+(.+)$", Pattern.CASE_INSENSITIVE);

    /**
     * 收紧后的白名单：避免 dir/echo/ipconfig 带任意参数做侦察或注入。
     */
    private static final List<Pattern> ALLOWED_COMMANDS = List.of(
            Pattern.compile("^dir$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^dir\\s+/[bBwW]$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^echo\\s+[\\w\\u4e00-\\u9fff .,:!?\\-]+$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^date(\\s*/t)?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^time(\\s*/t)?$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^whoami$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^hostname$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^ipconfig$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^ping\\s+-n\\s+[1-4]\\s+[\\w.\\-]+$", Pattern.CASE_INSENSITIVE),
            TYPE_COMMAND
    );

    @Tool(description = """
            在终端执行受控命令（白名单）。
            仅支持安全只读命令：dir/echo/date/time/whoami/hostname/ipconfig/ping/type。
            type 仅允许读取系统文件沙箱内的文件。
            不支持管道、重定向或任意脚本执行。
            """)
    public String executeTerminalCommand(@ToolParam(description = "要执行的白名单命令") String command) {
        if (command == null || command.isBlank()) {
            return ToolResultHelper.blankParam("终端命令", "命令");
        }

        String normalized = command.trim();
        if (containsShellMetacharacters(normalized) || !isAllowed(normalized)) {
            return ToolResultHelper.failure("终端命令", "命令不被允许，仅支持安全白名单命令");
        }

        Matcher typeMatcher = TYPE_COMMAND.matcher(normalized);
        if (typeMatcher.matches()) {
            return readSandboxFile(typeMatcher.group(1).trim());
        }

        return runProcess(normalized);
    }

    private String readSandboxFile(String relativeOrName) {
        try {
            Path safePath = SafePathUtil.resolveUnderSaveDir(relativeOrName);
            if (!Files.exists(safePath) || !Files.isRegularFile(safePath)) {
                return ToolResultHelper.failure("终端命令", "文件不存在或不是普通文件");
            }
            String content = Files.readString(safePath, Charset.forName(
                    System.getProperty("sun.jnu.encoding", "UTF-8")));
            if (content.length() > MAX_OUTPUT_CHARS) {
                content = content.substring(0, MAX_OUTPUT_CHARS) + "\n...[output truncated]";
            }
            return content;
        } catch (BusinessException e) {
            return ToolResultHelper.failure("终端命令", e.getMessage());
        } catch (Exception e) {
            log.warn("读取沙箱文件失败: {}", e.getMessage());
            return ToolResultHelper.failure("终端命令", "读取文件失败 - " + e.getMessage());
        }
    }

    /**
     * 在独立线程读 stdout，主线程 waitFor 超时，避免 readLine 阻塞导致超时失效。
     */
    private String runProcess(String normalized) {
        StringBuilder output = new StringBuilder();
        Process process = null;
        Thread readerThread = null;
        try {
            ProcessBuilder builder = new ProcessBuilder("cmd.exe", "/c", normalized);
            builder.redirectErrorStream(true);
            builder.directory(Path.of(FileConstant.FILE_SAVE_DIR).toFile());
            process = builder.start();

            Charset charset = Charset.forName(System.getProperty("sun.jnu.encoding", "GBK"));
            Process running = process;
            readerThread = new Thread(() -> {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(running.getInputStream(), charset))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        synchronized (output) {
                            if (output.length() >= MAX_OUTPUT_CHARS) {
                                output.append("\n...[output truncated]");
                                running.destroyForcibly();
                                break;
                            }
                            output.append(line).append("\n");
                        }
                    }
                } catch (IOException e) {
                    log.debug("读取命令输出结束: {}", e.getMessage());
                }
            }, "terminal-stdout-reader");
            readerThread.setDaemon(true);
            readerThread.start();

            boolean finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                joinQuietly(readerThread);
                return ToolResultHelper.failure("终端命令", "命令超时（" + TIMEOUT_SECONDS + " 秒）");
            }

            joinQuietly(readerThread);

            int exitCode = process.exitValue();
            synchronized (output) {
                if (exitCode != 0) {
                    output.append("命令执行失败，退出码: ").append(exitCode);
                }
                return output.toString();
            }
        } catch (IOException e) {
            return ToolResultHelper.failure("终端命令", "执行命令失败 - " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) {
                process.destroyForcibly();
            }
            joinQuietly(readerThread);
            return ToolResultHelper.failure("终端命令", "命令被中断");
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private void joinQuietly(Thread thread) {
        if (thread == null) {
            return;
        }
        try {
            thread.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean isAllowed(String command) {
        for (Pattern pattern : ALLOWED_COMMANDS) {
            if (pattern.matcher(command).matches()) {
                return true;
            }
        }
        return false;
    }

    private boolean containsShellMetacharacters(String command) {
        String lower = command.toLowerCase(Locale.ROOT);
        return lower.contains("&")
                || lower.contains("|")
                || lower.contains(">")
                || lower.contains("<")
                || lower.contains("^")
                || lower.contains("%")
                || lower.contains("`")
                || lower.contains("$")
                || lower.contains(";")
                || lower.contains("\n")
                || lower.contains("\r")
                || lower.contains("(")
                || lower.contains(")");
    }
}
