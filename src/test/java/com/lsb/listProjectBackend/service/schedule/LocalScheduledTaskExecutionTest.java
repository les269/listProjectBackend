package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTask;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTaskLog;
import com.lsb.listProjectBackend.mapper.schedule.LocalScheduledTaskMapper;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskLogRepository;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskRepository;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskHandler;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskResult;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 執行流程：啟動載入、觸發、防重疊、寫入紀錄與狀態。使用真的 Runner，Manager 以同步方式執行 job。 */
class LocalScheduledTaskExecutionTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 18, 30);

    private final LocalScheduledTaskRepository tasks = mock(LocalScheduledTaskRepository.class);
    private final LocalScheduledTaskLogRepository logs = mock(LocalScheduledTaskLogRepository.class);
    private final LocalScheduledTaskManager manager = mock(LocalScheduledTaskManager.class);
    private final SettingService settingService = mock(SettingService.class);
    private final LocalScheduledTaskHandler handler = mock(LocalScheduledTaskHandler.class);
    private final List<LocalScheduledTaskLog> savedLogs = new ArrayList<>();
    private final Map<String, LocalScheduledTask> stored = new HashMap<>();
    private final Map<String, Runnable> scheduledJobs = new HashMap<>();
    private LocalScheduledTaskServiceImpl service;

    @BeforeEach
    void setup() {
        when(handler.type()).thenReturn(Global.LocalScheduledTaskType.DISK_REFRESH);
        LocalScheduledTaskMapper mapper = Mappers.getMapper(LocalScheduledTaskMapper.class);
        service = new LocalScheduledTaskServiceImpl(tasks, new LocalScheduledTaskLogServiceImpl(logs, mapper),
                new LocalScheduledTaskRunner(List.of(handler)), manager, settingService, mapper);
        // 模擬 findRunnable 的 SQL 條件：已啟用，或手動執行
        when(tasks.findRunnable(anyString(), anyBoolean())).thenAnswer(call -> {
            LocalScheduledTask task = stored.get(call.<String>getArgument(0));
            boolean manual = call.getArgument(1);
            return task != null && (task.getEnabled() == 1 || manual) ? Optional.of(task) : Optional.empty();
        });
        when(tasks.findAllEnabled()).thenAnswer(call -> stored.values().stream()
                .filter(task -> task.getEnabled() == 1).toList());
        when(logs.save(any())).thenAnswer(call -> {
            LocalScheduledTaskLog log = call.getArgument(0);
            savedLogs.add(copy(log));
            return log;
        });
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return null;
        }).when(manager).runAsync(any());
        doAnswer(call -> {
            scheduledJobs.put(call.<LocalScheduledTaskTO>getArgument(0).taskId(), call.getArgument(2));
            return null;
        }).when(manager).reschedule(any(), any(), any());
        when(settingService.getSystemTimeZone()).thenReturn(Global.Timezones.ASIA_TAIPEI);
        when(manager.isEnabled()).thenReturn(true);
    }

    @Test
    void onReadyDoesNothingWhenScheduleDisabled() {
        store("t1", Global.ScheduleType.INTERVAL, START, 1, 1);
        when(manager.isEnabled()).thenReturn(false);

        service.onReady();

        verify(tasks, never()).markRunningAsFailed(any());
        verify(logs, never()).markRunningAsFailed(any(), any());
        verify(manager, never()).reschedule(any(), any(), any());
        verify(manager, never()).runAsync(any());
    }

    @Test
    void recordsSuccess() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.execute("t1", Global.ScheduledTaskTriggerType.MANUAL);

        assertEquals(Global.ScheduledTaskStatus.RUNNING, savedLogs.getFirst().getStatus());
        LocalScheduledTaskLog last = savedLogs.getLast();
        assertEquals(Global.ScheduledTaskStatus.SUCCESS, last.getStatus());
        assertEquals("ok", last.getMessage());
        assertEquals(Global.ScheduledTaskTriggerType.MANUAL, last.getTriggerType());
        verify(tasks).updateRunState(eq("t1"), any(), eq("SUCCESS"), eq("ok"));
        verify(logs, atLeastOnce()).deleteOverflow("t1", Global.LOCAL_SCHEDULED_TASK_LOG_KEEP);
        verify(tasks, never()).disableTask(anyString());
    }

    @Test
    void recordsFailureWithoutThrowing() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        when(handler.execute(any())).thenThrow(new IllegalStateException("boom"));

        service.execute("t1", Global.ScheduledTaskTriggerType.SCHEDULE);

        assertEquals(Global.ScheduledTaskStatus.FAILED, savedLogs.getLast().getStatus());
        assertEquals("IllegalStateException: boom", savedLogs.getLast().getMessage());
        verify(tasks).updateRunState(eq("t1"), any(), eq("FAILED"), eq("IllegalStateException: boom"));
    }

    @Test
    void disabledTaskSkipsAutomaticTriggersButAllowsManual() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 0);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.execute("t1", Global.ScheduledTaskTriggerType.SCHEDULE);
        service.execute("t1", Global.ScheduledTaskTriggerType.STARTUP);
        verify(handler, never()).execute(any());
        assertTrue(savedLogs.isEmpty());

        service.execute("t1", Global.ScheduledTaskTriggerType.MANUAL);
        verify(handler, times(1)).execute(any());
    }

    @Test
    void onceIsDisabledAfterAutomaticRunEvenWhenFailed() throws Exception {
        store("t1", Global.ScheduleType.ONCE, START, 0, 1);
        when(handler.execute(any())).thenThrow(new IllegalStateException("boom"));

        service.execute("t1", Global.ScheduledTaskTriggerType.STARTUP);

        verify(tasks).disableTask("t1");
    }

    @Test
    void manualRunDoesNotConsumeOnce() throws Exception {
        store("t1", Global.ScheduleType.ONCE, START, 0, 1);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.execute("t1", Global.ScheduledTaskTriggerType.MANUAL);

        verify(tasks, never()).disableTask(anyString());
    }

    @Test
    void skipsOverlappingRun() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(handler.execute(any())).thenAnswer(call -> {
            started.countDown();
            release.await(5, TimeUnit.SECONDS);
            return LocalScheduledTaskResult.success("ok");
        });

        Thread first = new Thread(() -> service.execute("t1", Global.ScheduledTaskTriggerType.SCHEDULE));
        first.start();
        assertTrue(started.await(5, TimeUnit.SECONDS));

        service.execute("t1", Global.ScheduledTaskTriggerType.MANUAL);
        release.countDown();
        first.join(5000);

        assertTrue(savedLogs.stream().anyMatch(log -> log.getStatus() == Global.ScheduledTaskStatus.SKIPPED
                && log.getTriggerType() == Global.ScheduledTaskTriggerType.MANUAL));
        verify(handler, times(1)).execute(any());
    }

    @Test
    void logWriteFailureDoesNotStopTask() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        doThrow(new IllegalStateException("db locked")).when(logs).save(any());
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.execute("t1", Global.ScheduledTaskTriggerType.SCHEDULE);

        verify(handler).execute(any());
        verify(tasks).updateRunState(eq("t1"), any(), eq("SUCCESS"), eq("ok"));
    }

    @Test
    void truncatesLongMessage() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("x".repeat(3000)));

        service.execute("t1", Global.ScheduledTaskTriggerType.SCHEDULE);

        assertEquals(2000, savedLogs.getLast().getMessage().length());
    }

    @Test
    void ignoresDeletedTask() throws Exception {
        service.execute("gone", Global.ScheduledTaskTriggerType.SCHEDULE);

        verify(handler, never()).execute(any());
        assertTrue(savedLogs.isEmpty());
    }

    @Test
    void scheduledJobRunsWithScheduleTrigger() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.onReady();
        scheduledJobs.get("t1").run();

        assertEquals(Global.ScheduledTaskTriggerType.SCHEDULE, savedLogs.getLast().getTriggerType());
    }

    @Test
    void manualRunUsesManualTrigger() throws Exception {
        store("t1", Global.ScheduleType.INTERVAL, START, 0, 1);
        when(tasks.existsById("t1")).thenReturn(true);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.run("t1");

        assertEquals(Global.ScheduledTaskTriggerType.MANUAL, savedLogs.getLast().getTriggerType());
    }

    @Test
    void onReadyMarksInterruptedRuns() {
        service.onReady();

        verify(tasks).markRunningAsFailed(LocalScheduledTaskServiceImpl.INTERRUPTED_MESSAGE);
        verify(logs).markRunningAsFailed(any(), eq(LocalScheduledTaskServiceImpl.INTERRUPTED_MESSAGE));
    }

    @Test
    void onReadyRunsForcedTasksOnStartup() throws Exception {
        store("interval-force", Global.ScheduleType.INTERVAL, START, 1, 1);
        store("interval", Global.ScheduleType.INTERVAL, START, 0, 1);
        store("none-force", Global.ScheduleType.NONE, null, 1, 1);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.onReady();

        assertEquals(Set.of("interval-force", "interval", "none-force"), scheduledJobs.keySet());
        assertEquals(Set.of("interval-force", "none-force"), startupTaskIds());
    }

    @Test
    void forcedOnceRunsOnlyOnStartupAndIsNotScheduledAgain() throws Exception {
        store("once-force", Global.ScheduleType.ONCE, START, 1, 1);
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        service.onReady();

        assertTrue(scheduledJobs.isEmpty());
        assertEquals(Set.of("once-force"), startupTaskIds());
    }

    @Test
    void overdueOnceIsScheduledWithoutStartupRun() {
        store("once", Global.ScheduleType.ONCE, LocalDateTime.of(2020, 1, 1, 0, 0), 0, 1);

        service.onReady();

        assertEquals(Set.of("once"), scheduledJobs.keySet());
        assertFalse(savedLogs.stream().anyMatch(log -> log.getTriggerType() == Global.ScheduledTaskTriggerType.STARTUP));
    }

    private Set<String> startupTaskIds() {
        return savedLogs.stream()
                .filter(log -> log.getTriggerType() == Global.ScheduledTaskTriggerType.STARTUP)
                .map(LocalScheduledTaskLog::getTaskId)
                .collect(Collectors.toSet());
    }

    private void store(String id, Global.ScheduleType scheduleType, LocalDateTime start, int forceRun, int enabled) {
        LocalScheduledTask entity = new LocalScheduledTask();
        entity.setTaskId(id);
        entity.setTaskType(Global.LocalScheduledTaskType.DISK_REFRESH);
        entity.setScheduleType(scheduleType);
        entity.setIntervalValue(scheduleType == Global.ScheduleType.NONE ? null : 1L);
        entity.setIntervalUnit(scheduleType == Global.ScheduleType.NONE ? null : Global.TimeUnit.DAY);
        entity.setStartTime(start);
        entity.setForceRunOnStartup(forceRun);
        entity.setEnabled(enabled);
        stored.put(id, entity);
    }

    private static LocalScheduledTaskLog copy(LocalScheduledTaskLog source) {
        LocalScheduledTaskLog log = new LocalScheduledTaskLog();
        log.setTaskId(source.getTaskId());
        log.setTriggerType(source.getTriggerType());
        log.setStartTime(source.getStartTime());
        log.setEndTime(source.getEndTime());
        log.setStatus(source.getStatus());
        log.setMessage(source.getMessage());
        return log;
    }
}
