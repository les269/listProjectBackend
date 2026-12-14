package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskLogTO;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewReqTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewTO;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTask;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTaskLog;
import com.lsb.listProjectBackend.mapper.schedule.LocalScheduledTaskMapper;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskRepository;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.service.common.SystemTimeZoneChangedEvent;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskHandler;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskResult;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 本機排程任務 CRUD、啟動載入與執行流程。資料存在 local DB，不需要 @UseDynamic。
 * <p>
 * 依賴方向：Service → Manager（何時執行）、Runner（handler 分派），兩者都不反向依賴 Service。
 * <p>
 * 任務沒有設定 timeZone 時使用系統時區（setting.system_time_zone），每個操作在進入點讀一次；
 * 系統時區改變時由 {@link SystemTimeZoneChangedEvent} 觸發重新排程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocalScheduledTaskServiceImpl implements LocalScheduledTaskService {
    private static final int DEFAULT_LOG_LIMIT = 20;
    private static final int MAX_LOG_LIMIT = Global.LOCAL_SCHEDULED_TASK_LOG_KEEP;
    private static final int DEFAULT_PREVIEW_COUNT = 5;
    private static final int MAX_PREVIEW_COUNT = 20;
    static final String INTERRUPTED_MESSAGE = "應用程式重啟，上次執行中斷";

    private final LocalScheduledTaskRepository taskRepository;
    private final LocalScheduledTaskLogService logService;
    private final LocalScheduledTaskRunner runner;
    private final LocalScheduledTaskManager manager;
    private final SettingService settingService;

    private final LocalScheduledTaskMapper mapper;

    // ===== 介面實作 =====

    @Override
    public List<LocalScheduledTaskTO> getAll() {
        return withNextRunTime(mapper.toDomainList(taskRepository.findAllOrdered()));
    }

    @Override
    public LocalScheduledTaskTO getById(String taskId) {
        Global.Timezones systemTimeZone = settingService.getSystemTimeZone();
        return taskRepository.findById(taskId).map(mapper::toDomain)
                .map(task -> withNextRunTime(task, systemTimeZone, ZonedDateTime.now())).orElse(null);
    }

    @Override
    public List<LocalScheduledTaskTO> getByTarget(Global.LocalScheduledTaskType taskType, String targetId) {
        if (taskType == null) {
            throw new LsbException(ErrorCode.SCHEDULED_TASK_TYPE_REQUIRED);
        }
        String normalizedTargetId = targetId == null ? "" : targetId.trim();
        return withNextRunTime(mapper.toDomainList(
                taskRepository.findByTaskTypeAndTargetId(taskType.name(), normalizedTargetId)));
    }

    @Override
    public LocalScheduledTaskTO update(LocalScheduledTaskTO to) {
        if (to == null || to.taskType() == null) {
            throw new LsbException(ErrorCode.SCHEDULED_TASK_TYPE_REQUIRED);
        }
        LocalScheduleCalculator.validate(to.scheduleType(), to.intervalValue(), to.intervalUnit());
        LocalScheduledTaskHandler handler = runner.findHandler(to.taskType())
                .orElseThrow(() -> new LsbException(ErrorCode.SCHEDULED_TASK_TYPE_UNSUPPORTED, "taskType", to.taskType()));
        handler.validate(to);

        Optional<LocalScheduledTask> existing = Utils.isBlank(to.taskId())
                ? Optional.empty()
                : taskRepository.findById(to.taskId().trim());

        Global.Timezones systemTimeZone = settingService.getSystemTimeZone();
        LocalScheduledTask entity = mapper.toEntity(to);
        entity.setTaskId(Utils.isBlank(to.taskId()) ? UUID.randomUUID().toString() : to.taskId().trim());
        entity.setTargetId(Utils.isBlank(to.targetId()) ? null : to.targetId().trim());
        applySchedule(entity, to, existing, LocalScheduleCalculator.resolveZone(to.timeZone(), systemTimeZone));
        // 執行狀態與建立時間由後端維護，不接受前端傳入
        entity.setLastRunTime(existing.map(LocalScheduledTask::getLastRunTime).orElse(null));
        entity.setLastStatus(existing.map(LocalScheduledTask::getLastStatus).orElse(null));
        entity.setLastMessage(existing.map(LocalScheduledTask::getLastMessage).orElse(null));
        entity.setCreatedTime(existing.map(LocalScheduledTask::getCreatedTime).orElse(null));
        entity.setUpdatedTime(null);

        LocalScheduledTaskTO saved = mapper.toDomain(taskRepository.save(entity));
        manager.reschedule(saved, LocalScheduleCalculator.resolveZone(saved.timeZone(), systemTimeZone),
                () -> execute(saved.taskId(), Global.ScheduledTaskTriggerType.SCHEDULE));
        return withNextRunTime(saved, systemTimeZone, ZonedDateTime.now());
    }

    @Override
    @Transactional
    public void delete(String taskId) {
        if (Utils.isBlank(taskId)) {
            return;
        }
        manager.cancel(taskId);
        logService.deleteByTaskId(taskId);
        taskRepository.deleteById(taskId);
    }

    @Override
    public void run(String taskId) {
        if (Utils.isBlank(taskId) || !taskRepository.existsById(taskId)) {
            throw new LsbException(ErrorCode.SCHEDULED_TASK_NOT_FOUND, "taskId", taskId);
        }
        if (runner.isRunning(taskId)) {
            throw new LsbException(ErrorCode.SCHEDULED_TASK_RUNNING, "taskId", taskId);
        }
        manager.runAsync(() -> execute(taskId, Global.ScheduledTaskTriggerType.MANUAL));
    }

    @Override
    public List<LocalScheduledTaskLogTO> getLogs(String taskId, Integer limit) {
        int size = limit == null || limit < 1 ? DEFAULT_LOG_LIMIT : Math.min(limit, MAX_LOG_LIMIT);
        return logService.getLatest(taskId, size);
    }

    @Override
    public LocalSchedulePreviewTO previewSchedule(LocalSchedulePreviewReqTO req) {
        if (req == null) {
            throw new LsbException(ErrorCode.SCHEDULE_SETTING_REQUIRED);
        }
        int count = req.count() == null || req.count() < 1 ? DEFAULT_PREVIEW_COUNT
                : Math.min(req.count(), MAX_PREVIEW_COUNT);
        ZoneId zone = LocalScheduleCalculator.resolveZone(req.timeZone(), settingService.getSystemTimeZone());
        List<Instant> times = LocalScheduleCalculator.preview(req.scheduleType(), req.intervalValue(),
                req.intervalUnit(), req.startTime(), zone, count, ZonedDateTime.now());
        LocalDateTime displayStart = req.scheduleType() == Global.ScheduleType.INTERVAL && req.startTime() == null
                ? null
                : req.startTime();
        String description = LocalScheduleCalculator.describe(req.scheduleType(), req.intervalValue(),
                req.intervalUnit(), displayStart, Boolean.TRUE.equals(req.forceRunOnStartup()));
        return new LocalSchedulePreviewTO(description, zone.getId(), times);
    }

    // ===== 啟動載入與執行 =====

    /**
     * 應用程式啟動完成後載入所有啟用中的任務。
     * <ul>
     * <li>forceRunOnStartup = 1：立即執行一次（STARTUP）</li>
     * <li>ONCE 且 forceRunOnStartup = 1：啟動時的執行即視為這一次，不再依原時間排程</li>
     * <li>ONCE 已過期：依原時間排程，Spring 會立即補跑</li>
     * </ul>
     * app.local-schedule.enabled = false 時什麼都不做：不載入任務，也不清理 RUNNING，
     * 以免把另一個共用 local DB 的程序正在執行的紀錄誤標為 FAILED。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!manager.isEnabled()) {
            log.info("app.local-schedule.enabled = false，不載入本機排程任務");
            return;
        }
        try {
            // 把上次中斷而殘留 RUNNING 的任務與紀錄標為 FAILED
            taskRepository.markRunningAsFailed(INTERRUPTED_MESSAGE);
            logService.markRunningAsFailed(INTERRUPTED_MESSAGE);
            List<LocalScheduledTaskTO> tasks = mapper.toDomainList(taskRepository.findAllEnabled());
            Global.Timezones systemTimeZone = settingService.getSystemTimeZone();
            tasks.forEach(task -> {
                boolean forceRun = Boolean.TRUE.equals(task.forceRunOnStartup());
                if (!(forceRun && task.scheduleType() == Global.ScheduleType.ONCE)) {
                    manager.reschedule(task, LocalScheduleCalculator.resolveZone(task.timeZone(), systemTimeZone),
                            () -> execute(task.taskId(), Global.ScheduledTaskTriggerType.SCHEDULE));
                }
                if (forceRun) {
                    manager.runAsync(() -> execute(task.taskId(), Global.ScheduledTaskTriggerType.STARTUP));
                }
            });
            log.info("已載入 {} 個本機排程任務", tasks.size());
        } catch (RuntimeException e) {
            log.error("載入本機排程任務失敗", e);
        }
    }

    /**
     * 系統時區改變後，重新排程啟用中且沒有設定 timeZone 的任務；startTime 會改用新時區解讀。
     * 排程關閉時 {@link LocalScheduledTaskManager#reschedule} 不會註冊，因此不需另外判斷。
     */
    @EventListener
    public void onSystemTimeZoneChanged(SystemTimeZoneChangedEvent event) {
        List<LocalScheduledTaskTO> tasks = mapper.toDomainList(taskRepository.findAllEnabled()).stream()
                .filter(task -> task.timeZone() == null)
                .toList();
        ZoneId zone = event.systemTimeZone().toZoneId();
        tasks.forEach(task -> manager.reschedule(task, zone,
                () -> execute(task.taskId(), Global.ScheduledTaskTriggerType.SCHEDULE)));
        log.info("系統時區改為 {}，已重新排程 {} 個未設定時區的任務", event.systemTimeZone(), tasks.size());
    }

    /**
     * 執行單一任務：防止同一任務重疊執行、分派 handler、寫入執行紀錄與狀態。
     * 任何例外都在此攔截，不會往外拋到 scheduler thread。
     */
    void execute(String taskId, Global.ScheduledTaskTriggerType triggerType) {
        if (!runner.tryAcquire(taskId)) {
            log.info("排程任務 {} 仍在執行中，略過本次 {} 觸發", taskId, triggerType);
            logService.save(createLog(taskId, triggerType, Global.ScheduledTaskStatus.SKIPPED, "上一次執行尚未結束，略過本次觸發"));
            return;
        }
        try {
            executeExclusively(taskId, triggerType);
        } catch (Throwable e) {
            log.error("排程任務 {} 執行流程發生未預期錯誤", taskId, e);
        } finally {
            runner.release(taskId);
        }
    }

    private void executeExclusively(String taskId, Global.ScheduledTaskTriggerType triggerType) {
        LocalScheduledTaskTO task = taskRepository
                .findRunnable(taskId, triggerType == Global.ScheduledTaskTriggerType.MANUAL)
                .map(mapper::toDomain)
                .orElse(null);
        if (task == null) {
            log.info("排程任務 {} 不存在或已停用，略過 {} 觸發", taskId, triggerType);
            return;
        }
        LocalScheduledTaskLog runLog = createLog(taskId, triggerType, Global.ScheduledTaskStatus.RUNNING, null);
        logService.save(runLog);
        taskRepository.updateRunState(taskId, runLog.getStartTime(), runLog.getStatus().name(), null);

        LocalScheduledTaskResult result = runner.execute(task);

        runLog.setEndTime(LocalDateTime.now());
        runLog.setStatus(result.status());
        runLog.setMessage(result.message());
        logService.save(runLog);
        taskRepository.updateRunState(taskId, runLog.getStartTime(), runLog.getStatus().name(), runLog.getMessage());

        // 如果是一次性任務，且非手動觸發，則執行完後停用該任務。
        boolean once = task.scheduleType() == Global.ScheduleType.ONCE;
        if (once && triggerType != Global.ScheduledTaskTriggerType.MANUAL) {
            taskRepository.disableTask(taskId);
        }
    }

    // ===== 輔助方法 =====

    /**
     * 依排程方式設定欄位：
     * <ul>
     * <li>NONE：清空間隔與開始時間</li>
     * <li>ONCE：開始時間 = 儲存時間 + 延遲；若延遲設定未變且原任務仍啟用，沿用原時間，避免改備註就延後執行</li>
     * <li>INTERVAL：使用前端指定的開始時間，留空為儲存當下（取到秒）</li>
     * </ul>
     */
    private static void applySchedule(LocalScheduledTask entity, LocalScheduledTaskTO to,
            Optional<LocalScheduledTask> existing, ZoneId zone) {
        ZonedDateTime now = ZonedDateTime.now(zone).truncatedTo(ChronoUnit.SECONDS);
        switch (to.scheduleType()) {
            case NONE -> {
                entity.setIntervalValue(null);
                entity.setIntervalUnit(null);
                entity.setStartTime(null);
            }
            case ONCE -> {
                LocalDateTime pendingStart = existing
                        .filter(old -> old.getScheduleType() == Global.ScheduleType.ONCE)
                        .filter(old -> Objects.equals(old.getIntervalValue(), to.intervalValue()))
                        .filter(old -> old.getIntervalUnit() == to.intervalUnit())
                        .filter(old -> old.getTimeZone() == to.timeZone())
                        .filter(old -> Integer.valueOf(1).equals(old.getEnabled()))
                        .filter(old -> old.getStartTime() != null)
                        .map(LocalScheduledTask::getStartTime)
                        .orElse(null);
                entity.setStartTime(pendingStart != null ? pendingStart
                        : LocalScheduleCalculator.onceStartTime(to.intervalValue(), to.intervalUnit(), now));
            }
            case INTERVAL -> entity.setStartTime(to.startTime() != null ? to.startTime() : now.toLocalDateTime());
        }
    }

    /** 建立紀錄，開始時間為現在；不是 RUNNING 時代表已結束，結束時間同開始時間。 */
    private static LocalScheduledTaskLog createLog(String taskId, Global.ScheduledTaskTriggerType triggerType,
            Global.ScheduledTaskStatus status, String message) {
        LocalDateTime now = LocalDateTime.now();
        LocalScheduledTaskLog runLog = new LocalScheduledTaskLog();
        runLog.setTaskId(taskId);
        runLog.setTriggerType(triggerType);
        runLog.setStartTime(now);
        runLog.setEndTime(status == Global.ScheduledTaskStatus.RUNNING ? null : now);
        runLog.setStatus(status);
        runLog.setMessage(message);
        return runLog;
    }

    private List<LocalScheduledTaskTO> withNextRunTime(List<LocalScheduledTaskTO> tasks) {
        Global.Timezones systemTimeZone = settingService.getSystemTimeZone();
        ZonedDateTime now = ZonedDateTime.now();
        return tasks.stream().map(task -> withNextRunTime(task, systemTimeZone, now)).toList();
    }

    private static LocalScheduledTaskTO withNextRunTime(LocalScheduledTaskTO task, Global.Timezones systemTimeZone,
            ZonedDateTime now) {
        return task.withNextRunTime(LocalScheduleCalculator.nextRunTime(task.scheduleType(), task.intervalValue(),
                task.intervalUnit(), task.startTime(), LocalScheduleCalculator.resolveZone(task.timeZone(),
                        systemTimeZone),
                task.enabled(), now).orElse(null));
    }
}
