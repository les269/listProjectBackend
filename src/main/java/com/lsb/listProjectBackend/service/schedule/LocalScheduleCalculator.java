package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.utils.Global;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 本機排程的時間計算。
 * <p>
 * INTERVAL 的第 k 次執行時間一律由 {@code start + k × 間隔} 計算，不從上一次往後累加，
 * 因此月底夾日不會累積：1/31 每月 → 2/28、3/31、4/30。
 * <p>
 * 加法交給 ZonedDateTime：毫秒～時加精確時間長度，日～年依曆法加，當地時刻固定。
 */
public final class LocalScheduleCalculator {
    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private LocalScheduleCalculator() {
    }

    public static ChronoUnit toChronoUnit(Global.TimeUnit unit) {
        return switch (unit) {
            case MILLI_SECOND -> ChronoUnit.MILLIS;
            case SECOND -> ChronoUnit.SECONDS;
            case MINUTE -> ChronoUnit.MINUTES;
            case HOUR -> ChronoUnit.HOURS;
            case DAY -> ChronoUnit.DAYS;
            case WEEK -> ChronoUnit.WEEKS;
            case MONTH -> ChronoUnit.MONTHS;
            case YEAR -> ChronoUnit.YEARS;
        };
    }

    /**
     * 任務實際使用的時區：任務有設定就用任務的，沒有就用系統時區（setting.system_time_zone）。
     * GMT_* 為固定偏移，地區時區會依夏令時間調整。
     */
    public static ZoneId resolveZone(Global.Timezones taskTimeZone, Global.Timezones systemTimeZone) {
        return (taskTimeZone == null ? systemTimeZone : taskTimeZone).toZoneId();
    }

    /**
     * 回傳 start + k × (value unit) 中，第一個嚴格晚於 after 的時間。
     * 一律從 start 計算第 k 次，不在上一次的結果上累加，因此月底夾日不會漂移。
     */
    public static ZonedDateTime nextAfter(ZonedDateTime start, long value, ChronoUnit unit, ZonedDateTime after) {
        if (value < 1) {
            throw new IllegalArgumentException("interval value must be positive");
        }
        if (start.isAfter(after)) {
            return start; // 起點還沒到，就是起點
        }
        long k = unit.between(start, after) / value; // 已經過了幾個間隔
        ZonedDateTime next = start.plus(k * value, unit);
        while (!next.isAfter(after)) { // 還沒超過參考時間就再往後一個間隔，通常 1～2 次
            k++;
            next = start.plus(k * value, unit);
        }
        return next;
    }

    /** 驗證排程設定，不合法時拋出 LsbException。 */
    public static void validate(Global.ScheduleType scheduleType, Long intervalValue, Global.TimeUnit intervalUnit) {
        if (scheduleType == null) {
            throw new LsbException(ErrorCode.SCHEDULE_TYPE_REQUIRED);
        }
        switch (scheduleType) {
            case NONE -> {
            }
            case ONCE -> {
                if (intervalValue == null || intervalValue < 0 || intervalUnit == null) {
                    throw new LsbException(ErrorCode.SCHEDULE_ONCE_INVALID);
                }
            }
            case INTERVAL -> {
                if (intervalValue == null || intervalValue < 1 || intervalUnit == null) {
                    throw new LsbException(ErrorCode.SCHEDULE_INTERVAL_INVALID);
                }
            }
        }
    }

    /** ONCE 的執行時間：基準時間加上延遲。 */
    public static LocalDateTime onceStartTime(long delayValue, Global.TimeUnit unit, ZonedDateTime base) {
        return base.plus(delayValue, toChronoUnit(unit)).toLocalDateTime();
    }

    /**
     * 計算 now 之後的下一次排程執行時間點；startTime 是 zone 的當地時間。
     * NONE 與停用任務回傳 empty；ONCE 回傳 startTime（若已過期代表將於啟動時補跑）。
     */
    public static Optional<Instant> nextRunTime(Global.ScheduleType scheduleType, Long intervalValue,
            Global.TimeUnit intervalUnit, LocalDateTime startTime, ZoneId zone, Boolean enabled,
            ZonedDateTime now) {
        if (Boolean.FALSE.equals(enabled) || scheduleType == null || startTime == null) {
            return Optional.empty();
        }
        return switch (scheduleType) {
            case NONE -> Optional.empty();
            case ONCE -> Optional.of(startTime.atZone(zone).toInstant());
            case INTERVAL -> {
                if (intervalValue == null || intervalValue < 1 || intervalUnit == null) {
                    yield Optional.empty();
                }
                ZonedDateTime next = nextAfter(startTime.atZone(zone), intervalValue, toChronoUnit(intervalUnit),
                        now.withZoneSameInstant(zone).minusNanos(1));
                yield Optional.of(next.toInstant());
            }
        };
    }

    /** 預覽接下來 count 次執行時間點；startTime 是 zone 的當地時間。 */
    public static List<Instant> preview(Global.ScheduleType scheduleType, Long intervalValue,
            Global.TimeUnit intervalUnit, LocalDateTime startTime, ZoneId zone, int count,
            ZonedDateTime now) {
        validate(scheduleType, intervalValue, intervalUnit);
        ZonedDateTime zonedNow = now.withZoneSameInstant(zone);
        List<Instant> result = new ArrayList<>();
        switch (scheduleType) {
            case NONE -> {
            }
            case ONCE -> result.add(onceStartTime(intervalValue, intervalUnit, zonedNow).atZone(zone).toInstant());
            case INTERVAL -> {
                ZonedDateTime start = (startTime == null ? zonedNow.toLocalDateTime() : startTime).atZone(zone);
                ChronoUnit unit = toChronoUnit(intervalUnit);
                ZonedDateTime cursor = nextAfter(start, intervalValue, unit, zonedNow.minusNanos(1));
                while (result.size() < count) {
                    result.add(cursor.toInstant());
                    cursor = nextAfter(start, intervalValue, unit, cursor);
                }
            }
        }
        return result;
    }

    /** 人類可讀的排程說明。 */
    public static String describe(Global.ScheduleType scheduleType, Long intervalValue, Global.TimeUnit intervalUnit,
            LocalDateTime startTime, boolean forceRunOnStartup) {
        String text = switch (scheduleType) {
            case NONE -> forceRunOnStartup ? "僅在啟動時執行" : "不排程";
            case ONCE -> "延遲 " + intervalValue + " " + unitLabel(intervalUnit) + "後執行一次";
            case INTERVAL -> "每 " + intervalValue + " " + unitLabel(intervalUnit) + "執行一次"
                    + (startTime == null ? "" : "，從 " + startTime.format(DISPLAY_FORMAT) + " 開始");
        };
        return forceRunOnStartup && scheduleType != Global.ScheduleType.NONE ? text + "；啟動時強制執行" : text;
    }

    private static String unitLabel(Global.TimeUnit unit) {
        return switch (unit) {
            case YEAR -> "年";
            case MONTH -> "個月";
            case WEEK -> "週";
            case DAY -> "天";
            case HOUR -> "小時";
            case MINUTE -> "分鐘";
            case SECOND -> "秒";
            case MILLI_SECOND -> "毫秒";
        };
    }
}
