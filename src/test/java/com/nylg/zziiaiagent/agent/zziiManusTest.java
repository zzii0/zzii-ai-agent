package com.nylg.zziiaiagent.agent;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
class zziiManusTest {

    @Resource
    private zziiManus zziiManus;

    @Test
    void test() {
       String userPrompt = """
                我的女朋友居住在上海静安区。请帮我完成以下任务：
                1. 找到距离静安区中心 5 公里内合适的约会地点；
                2. 对于每个推荐的约会地点，从网络下载该地点的真实图片（或代表性图片）；
                3. 结合这些下载的图片，制定一份详细的约会计划（包括时间、活动安排、餐饮建议等）；
                4. 最后将上述所有内容（文字 + 图片）整合输出为一份 PDF 文件，而且 PDF 中的所有文字内容必须使用中文。
                """;
        //String userPrompt = "帮我搜索并下载一些可爱的猫咪图片";
        String result = zziiManus.run(userPrompt);
        Assertions.assertNotNull(result);
    }

}