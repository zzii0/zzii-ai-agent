package com.nylg.zziiaiagent.tools;

import org.springframework.ai.tool.annotation.Tool;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 时间工具类，提供获取当前日期、时间
 */
public class DateTimeTool {

    // 默认日期时间格式
    private static final String DEFAULT_DATE_PATTERN = "yyyy-MM-dd";
    private static final String DEFAULT_DATETIME_PATTERN = "yyyy-MM-dd HH:mm:ss";


    @Tool(description = "获取当前日期")
    public String getCurrentDate() {
        String today = LocalDate.now().format(DateTimeFormatter.ofPattern(DEFAULT_DATE_PATTERN));
        return "当前日期：" + today;
    }



    @Tool(description = "获取当前日期和时间")
    public String getCurrentDateTime() {
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern(DEFAULT_DATETIME_PATTERN));
        return "当前日期时间：" + now;
    }
}