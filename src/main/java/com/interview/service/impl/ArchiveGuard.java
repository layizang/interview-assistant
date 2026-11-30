package com.interview.service.impl;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class ArchiveGuard {

    private final ConcurrentHashMap<Long, Boolean> generating = new ConcurrentHashMap<>();

    /** 抢到返回 true；已有生成中的流返回 false（调用方返回 409） */
    public boolean tryAcquire(Long conversationId) {
        return generating.putIfAbsent(conversationId, Boolean.TRUE) == null;
    }

    public void release(Long conversationId) {
        generating.remove(conversationId);
    }

    public boolean isGenerating(Long conversationId) {
        return generating.containsKey(conversationId);
    }
}
