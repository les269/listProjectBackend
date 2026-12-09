package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.config.log.ConsoleLogBuffer;
import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;
import com.lsb.listProjectBackend.service.stream.ConsoleLogStreamService;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** 定期把新增的主控台 log 批次推送給前端，避免大量輸出時每行都觸發一次 SSE；不存取資料庫。 */
@Service
public class ConsoleLogServiceImpl implements ConsoleLogService {
    private static final long PUSH_INTERVAL_MS = 500;

    private final ConsoleLogStreamService consoleLogStreamService;
    private final ScheduledExecutorService pushScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "console-log-push");
        thread.setDaemon(true);
        return thread;
    });
    /** 啟動時的最後推送序號 */
    private long lastPushedSeq = ConsoleLogBuffer.getLastSeq();

    public ConsoleLogServiceImpl(ConsoleLogStreamService consoleLogStreamService) {
        this.consoleLogStreamService = consoleLogStreamService;
        // 啟動後就開始排程推送，定時執行pushPending
        pushScheduler.scheduleWithFixedDelay(this::pushPending, PUSH_INTERVAL_MS, PUSH_INTERVAL_MS,
                TimeUnit.MILLISECONDS);
    }

    @Override
    public List<ConsoleLogTO> getRecent(Long afterSeq) {
        return ConsoleLogBuffer.getAfter(afterSeq);
    }

    void pushPending() {
        try {
            if (!consoleLogStreamService.hasSubscribers()) {
                // 沒人在看就不序列化；之後連上的前端會先用 getRecent 補抓
                lastPushedSeq = ConsoleLogBuffer.getLastSeq();
                return;
            }
            List<ConsoleLogTO> pending = ConsoleLogBuffer.getAfter(lastPushedSeq);
            if (!pending.isEmpty()) {
                // 只要有新 log 就推送，避免前端漏掉。即使前端斷線，重連後也會補抓。
                lastPushedSeq = pending.getLast().seq();
                consoleLogStreamService.publish(pending);
            }
        } catch (RuntimeException e) {
            // 例外若往外拋，排程會停止，之後就不再推送
            lastPushedSeq = ConsoleLogBuffer.getLastSeq();
        }
    }

    @PreDestroy
    public void shutdown() {
        pushScheduler.shutdownNow();
    }
}
