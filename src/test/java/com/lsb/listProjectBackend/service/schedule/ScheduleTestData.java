package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.utils.Global;

import java.time.LocalDateTime;
import java.util.Map;

/** 測試用的 LocalScheduledTaskTO 建構輔助。 */
final class ScheduleTestData {
    private ScheduleTestData() {
    }

    static LocalScheduledTaskTO task(String taskId, Global.LocalScheduledTaskType taskType, String targetId,
            Global.ScheduleType scheduleType, Long intervalValue, Global.TimeUnit intervalUnit,
            LocalDateTime startTime, Boolean forceRunOnStartup, Global.Timezones timeZone, Map<String, Object> params,
            Boolean enabled) {
        return new LocalScheduledTaskTO(taskId, taskType, targetId, scheduleType, intervalValue, intervalUnit,
                startTime, forceRunOnStartup, timeZone, params, enabled, null, null, null, null, null, null, null);
    }

    static LocalScheduledTaskTO disk(String taskId, Global.ScheduleType scheduleType, Long intervalValue,
            Global.TimeUnit intervalUnit, LocalDateTime startTime, Boolean forceRunOnStartup, Boolean enabled) {
        return task(taskId, Global.LocalScheduledTaskType.DISK_REFRESH, null, scheduleType, intervalValue,
                intervalUnit, startTime, forceRunOnStartup, null, null, enabled);
    }
}
