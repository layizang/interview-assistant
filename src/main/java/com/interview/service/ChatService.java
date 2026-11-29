package com.interview.service;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface ChatService {

    /**
     * 7.5 发送消息：校验 → 落用户消息 → 异步生成 → 返回 SSE。
     * 建流前的错误（401/403/404/409/400）直接抛 BizException，由全局异常处理返回统一返回体。
     */
    SseEmitter sendMessage(Long conversationId, String content);
}
