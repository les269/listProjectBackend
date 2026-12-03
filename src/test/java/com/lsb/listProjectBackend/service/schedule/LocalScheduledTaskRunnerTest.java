package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskHandler;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskResult;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LocalScheduledTaskRunnerTest {
    private final LocalScheduledTaskHandler handler = mock(LocalScheduledTaskHandler.class);
    private LocalScheduledTaskRunner runner;

    @BeforeEach
    void setup() {
        when(handler.type()).thenReturn(Global.LocalScheduledTaskType.DISK_REFRESH);
        runner = new LocalScheduledTaskRunner(List.of(handler));
    }

    @Test
    void executeReturnsHandlerResult() throws Exception {
        when(handler.execute(any())).thenReturn(LocalScheduledTaskResult.success("ok"));

        LocalScheduledTaskResult result = runner.execute(diskTask());

        assertEquals(Global.ScheduledTaskStatus.SUCCESS, result.status());
        assertEquals("ok", result.message());
    }

    @Test
    void executeConvertsExceptionToFailed() throws Exception {
        when(handler.execute(any())).thenThrow(new IllegalStateException("boom"));

        LocalScheduledTaskResult result = runner.execute(diskTask());

        assertEquals(Global.ScheduledTaskStatus.FAILED, result.status());
        assertEquals("IllegalStateException: boom", result.message());
    }

    @Test
    void executeWithoutHandlerIsFailed() {
        LocalScheduledTaskRunner empty = new LocalScheduledTaskRunner(List.of());

        LocalScheduledTaskResult result = empty.execute(diskTask());

        assertEquals(Global.ScheduledTaskStatus.FAILED, result.status());
    }

    @Test
    void tryAcquirePreventsOverlap() {
        assertTrue(runner.tryAcquire("t1"));
        assertTrue(runner.isRunning("t1"));
        assertFalse(runner.tryAcquire("t1"));

        runner.release("t1");

        assertFalse(runner.isRunning("t1"));
        assertTrue(runner.tryAcquire("t1"));
    }

    @Test
    void rejectsDuplicateHandlers() {
        LocalScheduledTaskHandler another = mock(LocalScheduledTaskHandler.class);
        when(another.type()).thenReturn(Global.LocalScheduledTaskType.DISK_REFRESH);
        assertThrows(IllegalStateException.class, () -> new LocalScheduledTaskRunner(List.of(handler, another)));
    }

    private static LocalScheduledTaskTO diskTask() {
        return ScheduleTestData.disk("t1", Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, null, false, true);
    }
}
