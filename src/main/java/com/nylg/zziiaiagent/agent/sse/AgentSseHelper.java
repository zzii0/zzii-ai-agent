package com.nylg.zziiaiagent.agent.sse;

import com.nylg.zziiaiagent.agent.model.SseEventType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * SSE 发送辅助类，统一事件格式与安全发送逻辑。
 */
@Component
@Slf4j
public class AgentSseHelper {

    public boolean sendEvent(SseEmitter emitter, SseEventType type) {
        return sendEvent(emitter, type, null);
    }

    public boolean sendEvent(SseEmitter emitter, SseEventType type, String payload) {
        return sendRaw(emitter, type.format(payload));
    }

    public boolean sendStep(SseEmitter emitter, int stepNumber, String stepResult) {
        return sendRaw(emitter, SseEventType.STEP.format("Step " + stepNumber + ": " + stepResult));
    }

    public boolean sendRaw(SseEmitter emitter, String data) {
        try {
            emitter.send(data);
            return true;
        } catch (Exception e) {
            log.warn("SSE发送失败，可能已停止: {}", e.getMessage());
            return false;
        }
    }

    public void completeSafely(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception e) {
            log.warn("SSE关闭失败（可能已完成）: {}", e.getMessage());
        }
    }
}
