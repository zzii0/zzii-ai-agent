package com.nylg.zziiaiagent.agent.util;

/**
 * 解析 AI 响应中的 [ASK_USER] 标记。
 */
public final class AskUserParser {

    public static final String ASK_USER_MARKER = "[ASK_USER]";

    private AskUserParser() {
    }

    /**
     * @return 问题内容；无标记时返回 null
     */
    public static String extractQuestion(String aiResponse) {
        if (aiResponse == null || !aiResponse.contains(ASK_USER_MARKER)) {
            return null;
        }
        int markerIndex = aiResponse.indexOf(ASK_USER_MARKER);
        return aiResponse.substring(markerIndex + ASK_USER_MARKER.length()).trim();
    }
}
