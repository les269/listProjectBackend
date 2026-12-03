package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskHandler;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskResult;
import com.lsb.listProjectBackend.utils.Global;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本機排程任務的執行器，不存取資料庫：
 * 管理 handler 對照、防止同一任務重疊執行、分派 handler 並把例外轉成 FAILED 結果。
 */
@Slf4j
@Component
public class LocalScheduledTaskRunner {
    private final Map<Global.LocalScheduledTaskType, LocalScheduledTaskHandler> handlerTypeMap;
    private final Set<String> runningTaskIds = ConcurrentHashMap.newKeySet();

    // handlerList 由 Spring 注入，裡面有多個不同 type 的 handler；在建構時轉成 Map 以便快速查找。
    public LocalScheduledTaskRunner(List<LocalScheduledTaskHandler> handlerList) {
        this.handlerTypeMap = new EnumMap<>(Global.LocalScheduledTaskType.class);
        for (LocalScheduledTaskHandler handler : handlerList) {
            var prev = handlerTypeMap.put(handler.type(), handler);
            if (prev != null) {
                throw new IllegalStateException("重複的排程 handler: " + handler.type());
            }
        }
    }

    /** 標記任務開始執行；同一任務已在執行中時回傳 false。成功後必須呼叫 {@link #release}。 */
    public boolean tryAcquire(String taskId) {
        return runningTaskIds.add(taskId);
    }

    public void release(String taskId) {
        runningTaskIds.remove(taskId);
    }

    public boolean isRunning(String taskId) {
        return runningTaskIds.contains(taskId);
    }

    public Optional<LocalScheduledTaskHandler> findHandler(Global.LocalScheduledTaskType type) {
        return Optional.ofNullable(type == null ? null : handlerTypeMap.get(type));
    }

    /** 呼叫 handler；任何例外都轉成 FAILED 結果，不會往外拋。 */
    public LocalScheduledTaskResult execute(LocalScheduledTaskTO task) {
        try {
            LocalScheduledTaskHandler handler = findHandler(task.taskType())
                    .orElseThrow(() -> new IllegalStateException("沒有對應的排程 handler: " + task.taskType()));
            return handler.execute(task);
        } catch (Throwable e) {
            log.error("排程任務 {} ({}) 執行失敗", task.taskId(), task.taskType(), e);
            return new LocalScheduledTaskResult(Global.ScheduledTaskStatus.FAILED, describe(e));
        }
    }

    private static String describe(Throwable e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.getClass().getSimpleName()
                : e.getClass().getSimpleName() + ": " + message;
    }
}
