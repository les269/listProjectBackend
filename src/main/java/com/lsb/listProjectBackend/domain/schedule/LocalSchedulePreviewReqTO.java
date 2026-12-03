package com.lsb.listProjectBackend.domain.schedule;

import com.lsb.listProjectBackend.utils.Global;

import java.time.LocalDateTime;

/**
 * 排程預覽請求，欄位意義同 {@link LocalScheduledTaskTO}。
 *
 * @param count 預覽次數，預設 5，上限 20；ONCE 固定 1 次，NONE 為 0 次
 */
public record LocalSchedulePreviewReqTO(
        Global.ScheduleType scheduleType,
        Long intervalValue,
        Global.TimeUnit intervalUnit,
        LocalDateTime startTime,
        Boolean forceRunOnStartup,
        Global.Timezones timeZone,
        Integer count) {
}
