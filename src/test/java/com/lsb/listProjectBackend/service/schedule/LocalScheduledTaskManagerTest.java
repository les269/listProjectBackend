package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class LocalScheduledTaskManagerTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 18, 30);

    private static final ZoneId ZONE = ZoneId.of("Asia/Taipei");
    private final TaskScheduler scheduler = mock(TaskScheduler.class);
    private final Runnable job = mock(Runnable.class);
    private final ScheduledFuture<?> future = mock(ScheduledFuture.class);
    private final LocalScheduledTaskManager manager = new LocalScheduledTaskManager(scheduler, true);

    @BeforeEach
    void setup() {
        doReturn(future).when(scheduler).schedule(any(Runnable.class), any(Trigger.class));
        doReturn(future).when(scheduler).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void registersIntervalTaskWithIntervalTrigger() {
        manager.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                START, false, true), ZONE, job);

        ArgumentCaptor<Runnable> scheduled = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Trigger> trigger = ArgumentCaptor.forClass(Trigger.class);
        verify(scheduler).schedule(scheduled.capture(), trigger.capture());
        assertInstanceOf(LocalIntervalTrigger.class, trigger.getValue());
        assertSame(job, scheduled.getValue());
        assertEquals(Set.of("t1"), manager.scheduledTaskIds());
    }

    @Test
    void registersOnceTaskAtStartInstant() {
        manager.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.ONCE, 30L, Global.TimeUnit.MINUTE,
                START, false, true), ZONE, job);

        ArgumentCaptor<Instant> instant = ArgumentCaptor.forClass(Instant.class);
        verify(scheduler).schedule(any(Runnable.class), instant.capture());
        assertEquals(START.atZone(ZONE).toInstant(), instant.getValue());
    }

    @Test
    void noneAndDisabledTasksAreNotScheduled() {
        manager.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.NONE, null, null, null, true, true), ZONE, job);
        manager.reschedule(ScheduleTestData.disk("t2", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                START, false, false), ZONE, job);

        verify(scheduler, never()).schedule(any(Runnable.class), any(Trigger.class));
        verify(scheduler, never()).schedule(any(Runnable.class), any(Instant.class));
        assertTrue(manager.scheduledTaskIds().isEmpty());
    }

    @Test
    void rescheduleCancelsPreviousFuture() {
        manager.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                START, false, true), ZONE, job);
        manager.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                START, false, false), ZONE, job);

        verify(future).cancel(false);
        assertTrue(manager.scheduledTaskIds().isEmpty());
    }

    @Test
    void overdueOnceIsScheduledAtOriginalInstant() {
        LocalDateTime past = LocalDateTime.of(2020, 1, 1, 0, 0);
        manager.reschedule(ScheduleTestData.disk("once", Global.ScheduleType.ONCE, 30L, Global.TimeUnit.MINUTE,
                past, false, true), ZONE, job);

        ArgumentCaptor<Instant> instant = ArgumentCaptor.forClass(Instant.class);
        verify(scheduler).schedule(any(Runnable.class), instant.capture());
        assertEquals(past.atZone(ZONE).toInstant(), instant.getValue());
        assertEquals(Set.of("once"), manager.scheduledTaskIds());
    }

    @Test
    void runAsyncSchedulesJobImmediately() {
        manager.runAsync(job);

        verify(scheduler).schedule(same(job), any(Instant.class));
    }

    @Test
    void disabledManagerDoesNotRegisterButStillRunsManually() {
        LocalScheduledTaskManager disabled = new LocalScheduledTaskManager(scheduler, false);

        disabled.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                START, false, true), ZONE, job);
        disabled.runAsync(job);

        verify(scheduler, never()).schedule(any(Runnable.class), any(Trigger.class));
        verify(scheduler).schedule(same(job), any(Instant.class));
        assertTrue(disabled.scheduledTaskIds().isEmpty());
    }

    @Test
    void destroyCancelsAll() {
        manager.reschedule(ScheduleTestData.disk("t1", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                START, false, true), ZONE, job);

        manager.destroy();

        verify(future).cancel(false);
        assertTrue(manager.scheduledTaskIds().isEmpty());
    }
}
