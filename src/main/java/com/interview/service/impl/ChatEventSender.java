package com.interview.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

/**
 * 聊天 SSE 事件发送（api.md 7.5）：meta / chunk / done / error。
 * 统一在这里兜住"客户端已断开"，生成逻辑不需要关心发送失败。
 */
@Slf4j
@Component
public class ChatEventSender {

    public void sendMeta(SseEmitter emitter, Long conversationId, Long userMessageId) {
        send(emitter, "meta", Map.of(
                "conversationId", String.valueOf(conversationId),
                "userMessageId", String.valueOf(userMessageId)));
    }

    public void sendChunk(SseEmitter emitter, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        send(emitter, "chunk", Map.of("text", text));
    }

    public void sendDone(SseEmitter emitter, Long assistantMessageId, String content) {
        send(emitter, "done", Map.of(
                "assistantMessageId", String.valueOf(assistantMessageId),
                "content", content));
    }

    public void sendError(SseEmitter emitter, String message) {
        send(emitter, "error", Map.of("message", message == null ? "生成失败" : message));
    }

    /** 结束连接；已断开/已超时时忽略 */
    public void complete(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception ignored) {
            // 已关闭
        }
    }

    private void send(SseEmitter emitter, String name, Object data) {
        try {
            emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            // 客户端断开不中断生成：这里只记 debug，回复仍会照常落库
            log.debug("SSE 推送失败 event={}：{}", name, e.getMessage());
        }
    }
}
