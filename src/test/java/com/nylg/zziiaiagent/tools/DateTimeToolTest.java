package com.nylg.zziiaiagent.tools;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest
@EnableAutoConfiguration(exclude = DataSourceAutoConfiguration.class)
class DateTimeToolTest {

    @Test
    void getCurrentDate() {
        DateTimeTool dateTimeTool = new DateTimeTool();
        String date = dateTimeTool.getCurrentDate();
        System.out.println(date);
    }

    @Test
    void getCurrentDateTimeWithHutool() {
        DateTimeTool dateTimeTool = new DateTimeTool();
        String dateTime = dateTimeTool.getCurrentDateTime();
        System.out.println(dateTime);
    }
}