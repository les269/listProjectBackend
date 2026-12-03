package com.lsb.listProjectBackend.service.schedule;

import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.TriggerContext;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;

/**
 * INTERVAL 排程的 Spring Trigger：下次執行時間 = start + k × 間隔，取嚴格晚於參考時間的最小值。
 * 執行時間對齊 start，不因重啟或執行耗時而漂移。
 */
public class LocalIntervalTrigger implements Trigger {
    private final ZonedDateTime start;
    private final long value;
    private final ChronoUnit unit;

    public LocalIntervalTrigger(ZonedDateTime start, long value, ChronoUnit unit) {
        this.start = start;
        this.value = value;
        this.unit = unit;
    }

    /** 參考時間的取法與 Spring CronTrigger 相同。 */
    @Override
    public Instant nextExecution(TriggerContext context) {
        Instant after = context.lastCompletion();
        if (after == null) {
            after = context.getClock().instant(); // 第一次：從現在算
        } else {
            Instant scheduled = context.lastScheduledExecution();
            if (scheduled != null && after.isBefore(scheduled)) {
                after = scheduled; // 時鐘提早觸發時，以預定時間為準
            }
        }
        return LocalScheduleCalculator.nextAfter(start, value, unit, after.atZone(start.getZone())).toInstant();
    }
}
