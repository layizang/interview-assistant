package com.interview.service.impl;

import com.interview.vo.AnswerEvaluationVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 评估流的进程内中枢：异步任务往这里 publish，SSE 连接从这里订阅。
 *
 * 生成与传输分离：生成只有一份，SSE 只是观察窗口。
 * 单实例内存实现；多实例部署要换 Redis pub/sub。
 */
@Slf4j
@Component
public class EvaluationStreamHub {

    /** 完成后保留一段时间，让"刚好晚一步"的客户端还能拿到完整事件 */
    private static final long KEEP_AFTER_FINISH_SECONDS = 60;

    private final ConcurrentHashMap<Long, Session> sessions = new ConcurrentHashMap<>();

    public Session create(Long answerId) {
        return sessions.computeIfAbsent(answerId, k -> new Session());
    }

    public boolean hasSession(Long answerId) {
        return sessions.containsKey(answerId);
    }

    /**
     * 订阅。同一份作答只允许一个活跃流；返回 false 表示已有连接。
     * 会先发 meta，再回放已产出的 chunk。
     */
    public boolean tryAttach(Long answerId, SseEmitter emitter) {
        Session s = sessions.get(answerId);
        if (s == null) {
            return false;
        }
        if (!s.streamTaken.compareAndSet(false, true)) {
            return false;
        }
        synchronized (s) {
            s.emitter = emitter;
            send(emitter, "meta", Map.of("status", "SUBMITTED"));
            for (String chunk : s.chunks) {
                send(emitter, "chunk", Map.of("text", chunk));
            }
            if (s.finished) {
                if (s.error == null) {
                    send(emitter, "done", s.result);
                } else {
                    send(emitter, "error", Map.of("message", s.error));
                }
                completeEmitter(emitter);
            }
        }
        return true;
    }

    /** 生成过程中推送一段正文；没有订阅者时只缓存，供晚连回放 */
    public void publish(Long answerId, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        Session s = sessions.get(answerId);
        if (s == null) {
            return;
        }
        s.chunks.add(text);
        SseEmitter emitter = s.emitter;
        if (emitter != null) {
            synchronized (s) {
                send(emitter, "chunk", Map.of("text", text));
            }
        }
    }

    public void complete(Long answerId, AnswerEvaluationVo result) {
        finish(answerId, result, null);
    }

    public void fail(Long answerId, String message) {
        finish(answerId, null, message == null ? "评估失败" : message);
    }

    private void finish(Long answerId, AnswerEvaluationVo result, String error) {
        Session s = sessions.get(answerId);
        if (s == null) {
            return;
        }
        s.result = result;
        s.error = error;
        s.finished = true;

        SseEmitter emitter = s.emitter;
        if (emitter != null) {
            synchronized (s) {
                if (error == null) {
                    send(emitter, "done", result);
                } else {
                    send(emitter, "error", Map.of("message", error));
                }
                completeEmitter(emitter);
            }
        }

        CompletableFuture.delayedExecutor(KEEP_AFTER_FINISH_SECONDS, TimeUnit.SECONDS)
                .execute(() -> sessions.remove(answerId));
    }

    /** 连接断开时释放占用，生成不受影响，新连接可以重新订阅并回放 */
    public void detach(Long answerId, SseEmitter emitter) {
        Session s = sessions.get(answerId);
        if (s == null) {
            return;
        }
        synchronized (s) {
            if (s.emitter == emitter) {
                s.emitter = null;
                s.streamTaken.set(false);
            }
        }
    }

    public void discard(Long answerId) {
        sessions.remove(answerId);
    }

    /** 状态不是 SUBMITTED 时，直接用一次性事件回应，不占用 Session */
    public void sendMeta(SseEmitter emitter, String status) {
        send(emitter, "meta", Map.of("status", status));
    }

    public void sendDone(SseEmitter emitter, AnswerEvaluationVo result) {
        send(emitter, "done", result);
    }

    public void sendError(SseEmitter emitter, String message) {
        send(emitter, "error", Map.of("message", message));
    }

    public void completeEmitter(SseEmitter emitter) {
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
            // 客户端断开或 emitter 已关闭：生成继续，这里只记 debug
            log.debug("SSE 推送失败 event={}：{}", name, e.getMessage());
        }
    }

    public static class Session {
        private final List<String> chunks = new CopyOnWriteArrayList<>();
        private volatile AnswerEvaluationVo result;
        private volatile String error;
        private volatile boolean finished;
        private final AtomicBoolean streamTaken = new AtomicBoolean(false);
        private volatile SseEmitter emitter;
    }
}
