package com.nylg.zziiaiagent;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.nylg.zziiaiagent.mapper")
@ComponentScan(
        basePackages = "com.nylg.zziiaiagent",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.REGEX,
                pattern = "com\\.nylg\\.zziiaiagent\\.demo\\..*"
        )
)
public class ZziiAiAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZziiAiAgentApplication.class, args);
    }
}
