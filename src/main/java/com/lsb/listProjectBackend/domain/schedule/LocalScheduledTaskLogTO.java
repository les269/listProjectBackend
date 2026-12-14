package com.lsb.listProjectBackend.domain.schedule;

import com.lsb.listProjectBackend.utils.Global;

import java.time.Instant;

public record LocalScheduledTaskLogTO(
        Long logId,
        String taskId,
        Global.ScheduledTaskTriggerType triggerType,
        Instant startTime,
        Instant endTime,
        Global.ScheduledTaskStatus status,
        String message) {
}
