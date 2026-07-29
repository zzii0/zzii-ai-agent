package com.nylg.zziiaiagent.util;

import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 从 classpath 加载逗号分隔的关键词/违禁词列表。
 */
@Slf4j
public final class KeywordListLoader {

    private KeywordListLoader() {
    }

    /**
     * @param resourcePath classpath 相对路径，如 document/prohibited-words.txt
     * @return 关键词列表；加载失败时返回空列表
     */
    public static List<String> loadCommaSeparated(String resourcePath) {
        List<String> words = new ArrayList<>();
        try (InputStream inputStream = KeywordListLoader.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (inputStream == null) {
                log.error("关键词资源不存在: {}", resourcePath);
                return words;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty()) {
                        for (String token : line.split(",")) {
                            String word = token.trim();
                            if (!word.isEmpty()) {
                                words.add(word);
                            }
                        }
                    }
                }
            }
            log.info("成功加载关键词库: {}，共{}个关键词", resourcePath, words.size());
        } catch (Exception e) {
            log.error("加载关键词库失败: {}", resourcePath, e);
        }
        return words;
    }
}
