package com.lsb.listProjectBackend.domain.schedule;

import com.lsb.listProjectBackend.utils.Global;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 本機排程任務。
 *
 * @param taskId            新增時可留空，由後端產生 UUID
 * @param taskType          任務類型
 * @param targetId          任務目標，依類型而定；目前的類型都不使用
 * @param scheduleType      NONE / ONCE / INTERVAL
 * @param intervalValue     ONCE 為延遲量（可為 0），INTERVAL 為間隔量（至少 1）
 * @param intervalUnit      intervalValue 的單位
 * @param startTime         第一次執行時間（timeZone 的當地時間）；INTERVAL 可指定，留空為儲存當下；ONCE 由後端計算
 * @param forceRunOnStartup 啟動時強制執行一次；停用中的任務一律不執行
 * @param timeZone          Global.Timezones，例如 GMT_P08；空值使用系統時區（setting.system_time_zone）
 * @param params            任務參數，依任務類型而定；SQLITE_BACKUP 為 configId 與 isFixed
 * @param enabled           是否啟用，空值視為啟用
 * @param lastRunTime       唯讀，最近一次執行時間（UTC 時間點）
 * @param nextRunTime       唯讀，下次排程執行時間（UTC 時間點）
 */
public record LocalScheduledTaskTO(
        String taskId,
        Global.LocalScheduledTaskType taskType,
        String targetId,
        Global.ScheduleType scheduleType,
        Long intervalValue,
        Global.TimeUnit intervalUnit,
        LocalDateTime startTime,
        Boolean forceRunOnStartup,
        Global.Timezones timeZone,
        Map<String, Object> params,
        Boolean enabled,
        String description,
        Instant lastRunTime,
        Global.ScheduledTaskStatus lastStatus,
        String lastMessage,
        Instant nextRunTime,
        Instant createdTime,
        Instant updatedTime) {

    public LocalScheduledTaskTO withNextRunTime(Instant value) {
        return new LocalScheduledTaskTO(taskId, taskType, targetId, scheduleType, intervalValue, intervalUnit,
                startTime, forceRunOnStartup, timeZone, params, enabled, description, lastRunTime, lastStatus,
                lastMessage, value, createdTime, updatedTime);
    }
}
