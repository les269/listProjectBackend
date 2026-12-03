package com.lsb.listProjectBackend.domain.schedule;

import com.lsb.listProjectBackend.utils.Global;

import java.time.LocalDateTime;

public record LocalScheduledTaskLogTO(
        Long logId,
        String taskId,
        Global.ScheduledTaskTriggerType triggerType,
        LocalDateTime startTime,
        LocalDateTime endTime,
        Global.ScheduledTaskStatus status,
        String message) {
}
