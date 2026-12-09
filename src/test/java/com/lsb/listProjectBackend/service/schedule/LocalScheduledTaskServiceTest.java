package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewReqTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewTO;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTask;
import com.lsb.listProjectBackend.mapper.schedule.LocalScheduledTaskMapper;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskLogRepository;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskRepository;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskHandler;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalScheduledTaskServiceTest {
    private final LocalScheduledTaskRepository tasks = mock(LocalScheduledTaskRepository.class);
    private final LocalScheduledTaskLogRepository logs = mock(LocalScheduledTaskLogRepository.class);
    private final LocalScheduledTaskRunner runner = mock(LocalScheduledTaskRunner.class);
    private final LocalScheduledTaskManager manager = mock(LocalScheduledTaskManager.class);
    private final LocalScheduledTaskHandler handler = mock(LocalScheduledTaskHandler.class);
    private final LocalScheduledTaskServiceImpl service = new LocalScheduledTaskServiceImpl(tasks,
            new LocalScheduledTaskLogServiceImpl(logs, Mappers.getMapper(LocalScheduledTaskMapper.class)),
            runner, manager, Mappers.getMapper(LocalScheduledTaskMapper.class));

    @BeforeEach
    void setup() {
        when(runner.findHandler(Global.LocalScheduledTaskType.DISK_REFRESH)).thenReturn(Optional.of(handler));
        when(tasks.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void createsIntervalTaskAndSchedulesIt() {
        LocalDateTime start = LocalDateTime.now().plusDays(1).withNano(0);
        LocalScheduledTaskTO saved = service.update(ScheduleTestData.disk(null, Global.ScheduleType.INTERVAL, 1L,
                Global.TimeUnit.DAY, start, true, null));

        assertNotNull(saved.taskId());
        assertEquals(start, saved.startTime());
        assertEquals(start, saved.nextRunTime());
        assertTrue(saved.enabled());
        assertTrue(saved.forceRunOnStartup());
        verify(handler).validate(any());
        verify(manager).reschedule(any(), any());
    }

    @Test
    void intervalWithoutStartUsesNow() {
        LocalDateTime before = LocalDateTime.now().withNano(0);
        LocalScheduledTaskTO saved = service.update(ScheduleTestData.disk(null, Global.ScheduleType.INTERVAL, 1L,
                Global.TimeUnit.HOUR, null, false, true));
        assertFalse(saved.startTime().isBefore(before));
        assertFalse(saved.forceRunOnStartup());
    }

    @Test
    void onceStartIsSaveTimePlusDelay() {
        LocalDateTime before = LocalDateTime.now().withNano(0);
        LocalScheduledTaskTO saved = service.update(ScheduleTestData.disk(null, Global.ScheduleType.ONCE, 30L,
                Global.TimeUnit.MINUTE, LocalDateTime.MIN, false, true));
        LocalDateTime after = LocalDateTime.now();

        assertFalse(saved.startTime().isBefore(before.plusMinutes(30)));
        assertFalse(saved.startTime().isAfter(after.plusMinutes(30)));
        assertEquals(saved.startTime(), saved.nextRunTime());
    }

    @Test
    void onceKeepsPendingStartWhenDelayUnchanged() {
        LocalDateTime pending = LocalDateTime.of(2026, 12, 1, 18, 30);
        when(tasks.findById("t1")).thenReturn(Optional.of(onceEntity(pending, 1)));

        LocalScheduledTaskTO saved = service.update(ScheduleTestData.disk("t1", Global.ScheduleType.ONCE, 30L,
                Global.TimeUnit.MINUTE, null, false, true));

        assertEquals(pending, saved.startTime());
    }

    @Test
    void onceIsRearmedWhenReEnabledOrDelayChanged() {
        LocalDateTime pending = LocalDateTime.of(2020, 1, 1, 0, 0);
        when(tasks.findById("done")).thenReturn(Optional.of(onceEntity(pending, 0)));
        LocalScheduledTaskTO reEnabled = service.update(ScheduleTestData.disk("done", Global.ScheduleType.ONCE, 30L,
                Global.TimeUnit.MINUTE, null, false, true));
        assertTrue(reEnabled.startTime().isAfter(LocalDateTime.now()));

        when(tasks.findById("changed")).thenReturn(Optional.of(onceEntity(pending, 1)));
        LocalScheduledTaskTO changed = service.update(ScheduleTestData.disk("changed", Global.ScheduleType.ONCE,
                45L, Global.TimeUnit.MINUTE, null, false, true));
        assertTrue(changed.startTime().isAfter(LocalDateTime.now().plusMinutes(40)));
    }

    @Test
    void noneClearsIntervalSettings() {
        LocalScheduledTaskTO saved = service.update(ScheduleTestData.disk(null, Global.ScheduleType.NONE, 5L,
                Global.TimeUnit.DAY, LocalDateTime.now(), true, true));
        assertNull(saved.intervalValue());
        assertNull(saved.intervalUnit());
        assertNull(saved.startTime());
        assertNull(saved.nextRunTime());
    }

    @Test
    void keepsServerManagedRunStateOnUpdate() {
        LocalScheduledTask existing = new LocalScheduledTask();
        existing.setTaskId("t1");
        LocalDateTime lastRun = LocalDateTime.of(2026, 11, 30, 3, 0);
        existing.setLastRunTime(lastRun);
        existing.setLastStatus(Global.ScheduledTaskStatus.SUCCESS);
        existing.setLastMessage("ok");
        when(tasks.findById("t1")).thenReturn(Optional.of(existing));

        LocalScheduledTaskTO request = new LocalScheduledTaskTO("t1", Global.LocalScheduledTaskType.DISK_REFRESH,
                null, Global.ScheduleType.NONE, null, null, null, false, null, null, false, null,
                LocalDateTime.MIN, Global.ScheduledTaskStatus.FAILED, "client", LocalDateTime.MIN, null, null);
        LocalScheduledTaskTO saved = service.update(request);

        assertEquals(lastRun, saved.lastRunTime());
        assertEquals(Global.ScheduledTaskStatus.SUCCESS, saved.lastStatus());
        assertEquals("ok", saved.lastMessage());
        assertFalse(saved.enabled());
        assertNull(saved.nextRunTime());
    }

    @Test
    void rejectsInvalidSchedule() {
        assertThrows(LsbException.class, () -> service.update(ScheduleTestData.disk(null,
                Global.ScheduleType.INTERVAL, 0L, Global.TimeUnit.DAY, null, false, true)));
        assertThrows(LsbException.class, () -> service.update(ScheduleTestData.disk(null,
                null, 1L, Global.TimeUnit.DAY, null, false, true)));
        assertThrows(LsbException.class, () -> service.update(ScheduleTestData.task(null, null, null,
                Global.ScheduleType.NONE, null, null, null, false, null, null, true)));
        verify(tasks, never()).save(any());
    }

    @Test
    void runRejectsRunningOrMissingTask() {
        when(tasks.existsById("t1")).thenReturn(true);
        when(runner.isRunning("t1")).thenReturn(true);
        LsbException conflict = assertThrows(LsbException.class, () -> service.run("t1"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatus());
        assertEquals(ErrorCode.SCHEDULED_TASK_RUNNING, conflict.getErrorCode());

        LsbException missing = assertThrows(LsbException.class, () -> service.run("none"));
        assertEquals(HttpStatus.NOT_FOUND, missing.getStatus());
        assertEquals(ErrorCode.SCHEDULED_TASK_NOT_FOUND, missing.getErrorCode());
        assertEquals("none", missing.getArgs().get("taskId"));
        verify(manager, never()).runAsync(any());
    }

    @Test
    void deleteCancelsAndRemovesLogs() {
        service.delete("t1");
        verify(manager).cancel("t1");
        verify(logs).deleteByTaskId("t1");
        verify(tasks).deleteById("t1");
    }

    @Test
    void previewsSchedule() {
        LocalSchedulePreviewTO preview = service.previewSchedule(new LocalSchedulePreviewReqTO(
                Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, LocalDateTime.of(2026, 1, 1, 18, 30),
                false, Global.Timezones.GMT_P08, 3));

        assertEquals(3, preview.nextRunTimes().size());
        preview.nextRunTimes().forEach(time -> {
            assertEquals(18, time.getHour());
            assertEquals(30, time.getMinute());
        });
        assertEquals("GMT+08:00", preview.timeZone());
        assertEquals("每 1 天執行一次，從 2026-01-01 18:30:00 開始", preview.description());
    }

    @Test
    void getByTargetNormalizesNullTarget() {
        when(tasks.findByTaskTypeAndTargetId("DISK_REFRESH", "")).thenReturn(List.of());
        service.getByTarget(Global.LocalScheduledTaskType.DISK_REFRESH, null);
        verify(tasks).findByTaskTypeAndTargetId("DISK_REFRESH", "");
    }

    private static LocalScheduledTask onceEntity(LocalDateTime start, int enabled) {
        LocalScheduledTask entity = new LocalScheduledTask();
        entity.setTaskId("t1");
        entity.setTaskType(Global.LocalScheduledTaskType.DISK_REFRESH);
        entity.setScheduleType(Global.ScheduleType.ONCE);
        entity.setIntervalValue(30L);
        entity.setIntervalUnit(Global.TimeUnit.MINUTE);
        entity.setStartTime(start);
        entity.setEnabled(enabled);
        return entity;
    }
}
