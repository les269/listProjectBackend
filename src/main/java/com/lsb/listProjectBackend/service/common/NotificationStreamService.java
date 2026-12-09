package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;
import com.lsb.listProjectBackend.domain.common.NotificationTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 管理前端的 SSE 連線並推播通知；不存取資料庫。 */
@Slf4j
@Service
public class NotificationStreamService {
    /** 連線逾時後前端 EventSource 會自動重連。 */
    private static final long EMITTER_TIMEOUT_MS = TimeUnit.MINUTES.toMillis(30);
    private static final long HEARTBEAT_SECONDS = 25;

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService heartbeat = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "notification-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    public NotificationStreamService() {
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

    /** 推送事件名稱為 notification，內容為本次新增或更新的通知。 */
    public void publish(List<NotificationTO> notifications) {
        if (!notifications.isEmpty()) {
            send(SseEmitter.event().name("notification").data(notifications));
        }
    }

    /** 推送事件名稱為 spider-job，內容為目前所有進行中（QUEUED / RUNNING）的爬蟲任務完整清單，空清單也會推送。 */
    public void publishSpiderJobs(List<SpiderJobTO> activeJobs) {
        send(SseEmitter.event().name("spider-job").data(activeJobs));
    }

    /** 推送事件名稱為 console-log，內容為上次推送後新增的主控台 log（依 seq 遞增）。 */
    public void publishConsoleLogs(List<ConsoleLogTO> consoleLogs) {
        if (!consoleLogs.isEmpty()) {
            send(SseEmitter.event().name("console-log").data(consoleLogs));
        }
    }

    private void send(SseEmitter.SseEventBuilder event) {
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

    @PreDestroy
    public void shutdown() {
        heartbeat.shutdownNow();
        emitters.forEach(SseEmitter::complete);
        emitters.clear();
    }
}
