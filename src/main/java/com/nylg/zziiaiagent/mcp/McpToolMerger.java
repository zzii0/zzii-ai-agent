package com.nylg.zziiaiagent.mcp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * MCP工具管理器
 */
@Component
@Slf4j
public class McpToolMerger {


    /**
     * 合并本地工具和MCP工具
     *
     * @param localTools 本地工具数组
     * @param mcpToolCallbackProvider MCP工具提供者
     * @return 合并后的工具数组
     */
    public ToolCallback[] mergeTools(ToolCallback[] localTools, ToolCallbackProvider mcpToolCallbackProvider) {
        // 创建一个用于存储所有工具的列表
        List<ToolCallback> allTools = new ArrayList<>();
        // 添加本地工具
        for (ToolCallback localTool : localTools) {
            allTools.add(localTool);
            log.info("加载本地工具: {}", localTool.getToolDefinition().name());
        }
        log.info("成功加载 {} 个本地工具", localTools.length);
        //获取MCP工具
        ToolCallback[] mcpTools = mcpToolCallbackProvider.getToolCallbacks();
        try {
            //添加MCP工具
            for (ToolCallback mcpTool : mcpTools) {
                allTools.add(mcpTool);
                log.info("加载MCP工具: {}", mcpTool.getToolDefinition().name());
            }
            log.info("成功加载 {} 个MCP工具", mcpTools.length);
        } catch (Exception e) {
            log.info("加载MCP工具失败，将仅使用本地工具: {}", e.getMessage());
        }
        log.info("工具合并完成，总工具数: {}", allTools.size());
        //返回所有工具
        return allTools.toArray(new ToolCallback[0]);
    }

}
