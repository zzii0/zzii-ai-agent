package com.nylg.zziiaiagent.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TerminalOperationToolTest {

    private final TerminalOperationTool tool = new TerminalOperationTool();

    @Test
    void rejectsBlankAndShellMetachar() {
        assertTrue(tool.executeTerminalCommand(" ").contains("不能为空"));
        assertTrue(tool.executeTerminalCommand("dir | findstr x").contains("不被允许"));
        assertTrue(tool.executeTerminalCommand("echo hi & whoami").contains("不被允许"));
    }

    @Test
    void rejectsLooseEchoAndIpconfigArgs() {
        assertTrue(tool.executeTerminalCommand("echo %PATH%").contains("不被允许"));
        assertTrue(tool.executeTerminalCommand("ipconfig /all").contains("不被允许"));
        assertTrue(tool.executeTerminalCommand("dir /s").contains("不被允许"));
    }

    @Test
    void rejectsReconCommands() {
        assertTrue(tool.executeTerminalCommand("whoami").contains("不被允许"));
        assertTrue(tool.executeTerminalCommand("hostname").contains("不被允许"));
        assertTrue(tool.executeTerminalCommand("ipconfig").contains("不被允许"));
        assertTrue(tool.executeTerminalCommand("ping -n 1 8.8.8.8").contains("不被允许"));
    }

    @Test
    void allowsSafeCommands() {
        String echo = tool.executeTerminalCommand("echo hello");
        assertFalse(echo.contains("不被允许"), echo);
        assertTrue(echo.toLowerCase().contains("hello") || echo.contains("hello"));
        String date = tool.executeTerminalCommand("date /t");
        assertFalse(date.contains("不被允许"), date);
    }
}
