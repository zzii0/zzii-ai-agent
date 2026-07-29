package com.nylg.zziiimagesearchmcpserver;

import com.nylg.zziiimagesearchmcpserver.tools.ImageSearchTool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;


@SpringBootApplication
public class ZziiImageSearchMcpServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZziiImageSearchMcpServerApplication.class, args);
    }

    @Bean
    public ImageSearchTool imageSearchTool() {
        return new ImageSearchTool();
    }

    @Bean
    public ToolCallbackProvider imageSearchToolProvider(ImageSearchTool imageSearchTool) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(imageSearchTool)
                .build();
    }


}
