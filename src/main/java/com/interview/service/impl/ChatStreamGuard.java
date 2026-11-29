package com.interview.service.impl;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 会话级单流锁：同一会话同时只允许一个生成中的流（api.md 7.5）。
 *
 * 只管"有没有在生成"，不做晚连回放——聊天是请求-响应，断线重发即可。
 * 单实例内存实现，与 EvaluationStreamHub 的边界一致。
 */
@Component
public class ChatStreamGuard {

    private final ConcurrentHashMap<Long, Boolean> generating = new ConcurrentHashMap<>();

    /** 抢到返回 true；已有生成中的流返回 false（调用方返回 409） */
    public boolean tryAcquire(Long conversationId) {
        return generating.putIfAbsent(conversationId, Boolean.TRUE) == null;
    }

    /** 生成结束（成功/失败/投递失败）必须调用，否则会话永远锁死 */
    public void release(Long conversationId) {
        generating.remove(conversationId);
    }

    public boolean isGenerating(Long conversationId) {
        return generating.containsKey(conversationId);
    }
}
