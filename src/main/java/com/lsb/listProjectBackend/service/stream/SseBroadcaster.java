package com.lsb.listProjectBackend.service.stream;

import lombok.extern.slf4j.Slf4j;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 一條 SSE 串流的連線管理：訂閱、心跳、廣播與斷線清理；不存取資料庫。
 * 不是 Spring bean，由各串流的 Service 各自建立一個，串流之間互不影響。
 */
@Slf4j
public class SseBroadcaster {
    /** 連線逾時後前端 EventSource 會自動重連。 */
    private static final long EMITTER_TIMEOUT_MS = TimeUnit.MINUTES.toMillis(30);
    private static final long HEARTBEAT_SECONDS = 25;

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService heartbeat;

    /** name 用於心跳執行緒名稱（{name}-sse-heartbeat），方便從 log 的 thread 欄位辨認。 */
    public SseBroadcaster(String name) {
        heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, name + "-sse-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        // 定期送註解行，避免閒置連線被代理或瀏覽器切斷
        heartbeat.scheduleAtFixedRate(() -> send(SseEmitter.event().comment("heartbeat")),
                HEARTBEAT_SECONDS, HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(error -> emitters.remove(emitter));
        emitters.add(emitter);
        try {
            emitter.send(SseEmitter.event().comment("connected"));
        } catch (IOException | IllegalStateException e) {
            emitters.remove(emitter);
        }
        return emitter;
    }

    public boolean hasSubscribers() {
        return !emitters.isEmpty();
    }

    public void send(SseEmitter.SseEventBuilder event) {
        // build() 只能呼叫一次，所有連線共用同一份內容
        Set<ResponseBodyEmitter.DataWithMediaType> data = event.build();
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(data);
            } catch (IOException | IllegalStateException e) {
                log.debug("SSE 連線已中斷，移除訂閱", e);
                emitters.remove(emitter);
            }
        }
    }

    public void shutdown() {
        heartbeat.shutdownNow();
        emitters.forEach(SseEmitter::complete);
        emitters.clear();
    }
}
