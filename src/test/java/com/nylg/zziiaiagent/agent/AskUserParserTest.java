package com.nylg.zziiaiagent.agent;

import com.nylg.zziiaiagent.agent.model.StepOutcome;
import com.nylg.zziiaiagent.agent.util.AskUserParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AskUserParserTest {

    @Test
    void extractQuestion_returnsNullWhenNoMarker() {
        assertNull(AskUserParser.extractQuestion("普通回复"));
        assertNull(AskUserParser.extractQuestion(null));
    }

    @Test
    void extractQuestion_extractsAfterMarker() {
        assertEquals("你的预算是多少？",
                AskUserParser.extractQuestion("[ASK_USER]你的预算是多少？"));
        assertEquals("你的预算是多少？",
                AskUserParser.extractQuestion("思考中...\n[ASK_USER]  你的预算是多少？  "));
    }
}
