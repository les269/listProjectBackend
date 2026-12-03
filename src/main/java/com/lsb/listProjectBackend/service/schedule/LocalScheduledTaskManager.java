package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.utils.Global;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

/**
 * 管理本機排程任務的註冊與取消，只負責「何時執行」；執行內容由呼叫端以 {@link Runnable} 傳入。
 * <p>
 * 優先順序：停用（enabled = 0）的任務不會被載入，因此不排程、不在啟動時執行、不補跑；只能手動執行。
 * <p>
 * 內部自建 {@link ThreadPoolTaskScheduler}，不註冊為 Spring bean，
 * 以免它（同時是 Executor）取代 Spring Boot 自動設定的 applicationTaskExecutor。
 */
@Slf4j
@Component
public class LocalScheduledTaskManager implements DisposableBean {
    private static final int POOL_SIZE = 2;

    private final TaskScheduler taskScheduler;
    private final ThreadPoolTaskScheduler threadPoolTaskScheduler;
    private final Map<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();

    @Autowired
    public LocalScheduledTaskManager() {
        this(createScheduler());
    }

    LocalScheduledTaskManager(TaskScheduler taskScheduler) {
        this.taskScheduler = taskScheduler;
        this.threadPoolTaskScheduler = taskScheduler instanceof ThreadPoolTaskScheduler pool ? pool : null;
    }

    private static ThreadPoolTaskScheduler createScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(POOL_SIZE);
        scheduler.setThreadNamePrefix("local-sched-");
        scheduler.setRemoveOnCancelPolicy(true);
        scheduler.setWaitForTasksToCompleteOnShutdown(false);
        scheduler.setErrorHandler(e -> log.error("本機排程任務發生未處理錯誤", e));
        scheduler.initialize();
        return scheduler;
    }

    /** 依最新設定重新註冊，到時間執行 job；停用或 NONE 的任務只會被取消。 */
    public synchronized void reschedule(LocalScheduledTaskTO task, Runnable job) {
        cancel(task.taskId());
        if (Boolean.FALSE.equals(task.enabled()) || task.scheduleType() == null
                || task.scheduleType() == Global.ScheduleType.NONE || task.startTime() == null) {
            return;
        }
        try {
            ZoneId zone = LocalScheduleCalculator.resolveZone(task.timeZone());
            ScheduledFuture<?> future = switch (task.scheduleType()) {
                case ONCE -> taskScheduler.schedule(job, task.startTime().atZone(zone).toInstant());
                case INTERVAL -> taskScheduler.schedule(job, new LocalIntervalTrigger(
                        task.startTime().atZone(zone), task.intervalValue(),
                        LocalScheduleCalculator.toChronoUnit(task.intervalUnit())));
                case NONE -> null;
            };
            if (future != null) {
                futures.put(task.taskId(), future);
            }
        } catch (RuntimeException e) {
            log.error("註冊本機排程任務 {} 失敗: {}", task.taskId(), e.getMessage(), e);
        }
    }

    public synchronized void cancel(String taskId) {
        ScheduledFuture<?> future = futures.remove(taskId);
        if (future != null) {
            future.cancel(false);
        }
    }

    /** 非同步立即執行一次。 */
    public void runAsync(Runnable job) {
        taskScheduler.schedule(job, Instant.now());
    }

    public Set<String> scheduledTaskIds() {
        return Set.copyOf(futures.keySet());
    }

    @Override
    public void destroy() {
        futures.values().forEach(future -> future.cancel(false));
        futures.clear();
        if (threadPoolTaskScheduler != null) {
            threadPoolTaskScheduler.shutdown();
        }
    }
}
