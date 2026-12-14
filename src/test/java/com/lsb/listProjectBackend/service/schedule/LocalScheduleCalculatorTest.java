package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.support.SimpleTriggerContext;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LocalScheduleCalculatorTest {
    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final ZoneId GMT_P08 = Global.Timezones.GMT_P08.toZoneId();
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    private static ZonedDateTime at(String text) {
        return LocalDateTime.parse(text).atZone(TAIPEI);
    }

    /** 從 start 開始，依序取得 count 次執行時間。 */
    private static List<LocalDateTime> sequence(ZonedDateTime start, long value, ChronoUnit unit, int count) {
        List<LocalDateTime> result = new ArrayList<>();
        ZonedDateTime cursor = LocalScheduleCalculator.nextAfter(start, value, unit, start.minusNanos(1));
        while (result.size() < count) {
            result.add(cursor.toLocalDateTime());
            cursor = LocalScheduleCalculator.nextAfter(start, value, unit, cursor);
        }
        return result;
    }

    @Test
    void monthEndDoesNotDrift() {
        assertEquals(List.of(
                LocalDateTime.parse("2026-01-31T18:30"),
                LocalDateTime.parse("2026-02-28T18:30"),
                LocalDateTime.parse("2026-03-31T18:30"),
                LocalDateTime.parse("2026-04-30T18:30"),
                LocalDateTime.parse("2026-05-31T18:30")),
                sequence(at("2026-01-31T18:30"), 1, ChronoUnit.MONTHS, 5));
    }

    @Test
    void leapDayYearly() {
        assertEquals(List.of(
                LocalDateTime.parse("2028-02-29T00:00"),
                LocalDateTime.parse("2029-02-28T00:00"),
                LocalDateTime.parse("2030-02-28T00:00"),
                LocalDateTime.parse("2031-02-28T00:00"),
                LocalDateTime.parse("2032-02-29T00:00")),
                sequence(at("2028-02-29T00:00"), 1, ChronoUnit.YEARS, 5));
    }

    @Test
    void dailyAtFixedTimeFromPastStart() {
        ZonedDateTime next = LocalScheduleCalculator.nextAfter(at("2026-01-01T18:30"), 1, ChronoUnit.DAYS,
                at("2026-12-01T20:00"));
        assertEquals(LocalDateTime.parse("2026-12-02T18:30"), next.toLocalDateTime());
    }

    @Test
    void multiMonthIntervalFromStart() {
        ZonedDateTime next = LocalScheduleCalculator.nextAfter(at("2026-01-31T00:00"), 3, ChronoUnit.MONTHS,
                at("2026-05-01T00:00"));
        assertEquals(LocalDateTime.parse("2026-07-31T00:00"), next.toLocalDateTime());
    }

    @Test
    void timeBasedUnitsUseExactArithmetic() {
        ZonedDateTime start = at("2026-12-01T00:00");
        assertEquals(LocalDateTime.parse("2026-12-01T00:00:00.750"), LocalScheduleCalculator.nextAfter(
                start, 250, ChronoUnit.MILLIS, at("2026-12-01T00:00:00.600")).toLocalDateTime());
        assertEquals(LocalDateTime.parse("2026-12-01T21:00"), LocalScheduleCalculator.nextAfter(
                start, 7, ChronoUnit.HOURS, at("2026-12-01T15:00")).toLocalDateTime());
    }

    @Test
    void resultIsStrictlyAfterReference() {
        ZonedDateTime start = at("2026-12-01T18:30");
        assertEquals(start, LocalScheduleCalculator.nextAfter(start, 1, ChronoUnit.DAYS, start.minusNanos(1)));
        assertEquals(at("2026-12-02T18:30"), LocalScheduleCalculator.nextAfter(start, 1, ChronoUnit.DAYS, start));
        assertEquals(at("2026-12-01T18:31"), LocalScheduleCalculator.nextAfter(start, 1, ChronoUnit.MINUTES, start));
    }

    @Test
    void futureStartIsReturnedAsIs() {
        ZonedDateTime start = at("2027-01-01T00:00");
        assertEquals(start, LocalScheduleCalculator.nextAfter(start, 1, ChronoUnit.YEARS, at("2026-12-01T00:00")));
    }

    @Test
    void previewForEachScheduleType() {
        ZonedDateTime now = at("2026-12-01T10:00");
        assertEquals(List.of(), LocalScheduleCalculator.preview(Global.ScheduleType.NONE, null, null, null,
                GMT_P08, 5, now));
        assertEquals(List.of(Instant.parse("2026-12-01T02:30:00Z")), LocalScheduleCalculator.preview(
                Global.ScheduleType.ONCE, 30L, Global.TimeUnit.MINUTE, null, GMT_P08, 5, now));
        assertEquals(List.of(Instant.parse("2026-12-01T10:30:00Z"), Instant.parse("2026-12-02T10:30:00Z")),
                LocalScheduleCalculator.preview(Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                        LocalDateTime.parse("2026-11-01T18:30"), GMT_P08, 2, now));
    }

    @Test
    void nextRunTimeRespectsEnabledAndType() {
        ZonedDateTime now = at("2026-12-01T10:00");
        LocalDateTime start = LocalDateTime.parse("2026-11-01T18:30");
        assertEquals(Optional.of(Instant.parse("2026-12-01T10:30:00Z")), LocalScheduleCalculator.nextRunTime(
                Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, start, GMT_P08, true, now));
        assertEquals(Optional.empty(), LocalScheduleCalculator.nextRunTime(
                Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, start, GMT_P08, false, now));
        assertEquals(Optional.of(Instant.parse("2026-11-01T10:30:00Z")), LocalScheduleCalculator.nextRunTime(
                Global.ScheduleType.ONCE, 1L, Global.TimeUnit.DAY, start, GMT_P08, true, now));
        assertEquals(Optional.empty(), LocalScheduleCalculator.nextRunTime(
                Global.ScheduleType.NONE, null, null, null, GMT_P08, true, now));
    }

    @Test
    void validatesScheduleSettings() {
        assertThrows(LsbException.class, () -> LocalScheduleCalculator.validate(null, null, null));
        assertThrows(LsbException.class, () -> LocalScheduleCalculator.validate(
                Global.ScheduleType.INTERVAL, 0L, Global.TimeUnit.DAY));
        assertThrows(LsbException.class, () -> LocalScheduleCalculator.validate(
                Global.ScheduleType.INTERVAL, 1L, null));
        assertThrows(LsbException.class, () -> LocalScheduleCalculator.validate(
                Global.ScheduleType.ONCE, -1L, Global.TimeUnit.MINUTE));
        LocalScheduleCalculator.validate(Global.ScheduleType.ONCE, 0L, Global.TimeUnit.MINUTE);
        LocalScheduleCalculator.validate(Global.ScheduleType.NONE, null, null);
    }

    @Test
    void resolvesGlobalTimezones() {
        assertEquals("GMT+08:00",
                LocalScheduleCalculator.resolveZone(Global.Timezones.GMT_P08, Global.Timezones.UTC).getId());
        assertEquals("GMT-12:00",
                LocalScheduleCalculator.resolveZone(Global.Timezones.GMT_M12, Global.Timezones.UTC).getId());
        assertEquals("America/New_York",
                LocalScheduleCalculator.resolveZone(Global.Timezones.AMERICA_NEW_YORK, Global.Timezones.UTC).getId());
        // 所有列舉值都必須能轉成 ZoneId
        for (Global.Timezones timezone : Global.Timezones.values()) {
            LocalScheduleCalculator.resolveZone(timezone, Global.Timezones.UTC);
        }
    }

    @Test
    void taskWithoutTimeZoneUsesSystemTimeZone() {
        assertEquals("Asia/Taipei",
                LocalScheduleCalculator.resolveZone(null, Global.Timezones.ASIA_TAIPEI).getId());
        assertEquals("GMT+08:00",
                LocalScheduleCalculator.resolveZone(Global.Timezones.GMT_P08, Global.Timezones.AMERICA_NEW_YORK)
                        .getId());
    }

    @Test
    void systemTimeZoneWithDaylightSavingShiftsTasksWithoutTimeZone() {
        // 任務沒有設定時區、系統時區為美東：當地 09:30 固定，UTC 時間點隨夏令時間改變
        ZoneId zone = LocalScheduleCalculator.resolveZone(null, Global.Timezones.AMERICA_NEW_YORK);
        ZonedDateTime now = LocalDateTime.parse("2026-03-06T00:00").atZone(NEW_YORK);
        assertEquals(List.of(Instant.parse("2026-03-07T14:30:00Z"), Instant.parse("2026-03-08T13:30:00Z")),
                LocalScheduleCalculator.preview(Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY,
                        LocalDateTime.parse("2026-03-07T09:30"), zone, 2, now));
    }

    @Test
    void regionTimezoneFollowsDaylightSaving() {
        // 2026-03-08 美東 02:00 跳到 03:00：當天 02:30 不存在而順延到 03:30，隔天回到 02:30
        ZonedDateTime now = LocalDateTime.parse("2026-03-06T00:00").atZone(NEW_YORK);
        List<LocalDateTime> localTimes = LocalScheduleCalculator.preview(Global.ScheduleType.INTERVAL, 1L,
                Global.TimeUnit.DAY, LocalDateTime.parse("2026-03-06T02:30"), NEW_YORK, 4, now).stream()
                .map(instant -> LocalDateTime.ofInstant(instant, NEW_YORK))
                .toList();
        assertEquals(List.of(LocalDateTime.parse("2026-03-06T02:30"), LocalDateTime.parse("2026-03-07T02:30"),
                LocalDateTime.parse("2026-03-08T03:30"), LocalDateTime.parse("2026-03-09T02:30")), localTimes);
        // 當地時間固定 09:30，實際時刻隨夏令時間改變：冬令為台灣 22:30，夏令為台灣 21:30
        ZoneId newYork = LocalScheduleCalculator.resolveZone(Global.Timezones.AMERICA_NEW_YORK, Global.Timezones.UTC);
        assertEquals(at("2026-12-09T22:30").toInstant(),
                LocalDateTime.parse("2026-12-09T09:30").atZone(newYork).toInstant());
        assertEquals(at("2026-07-09T21:30").toInstant(),
                LocalDateTime.parse("2026-07-09T09:30").atZone(newYork).toInstant());
    }

    @Test
    void timeZoneShiftsActualInstant() {
        ZonedDateTime now = at("2026-12-01T10:00");
        LocalDateTime start = LocalDateTime.parse("2026-11-01T18:30");
        // 同樣是當地 18:30：GMT+08:00 為台灣 18:30，GMT+00:00 為台灣 2026-12-02 02:30
        assertEquals(Optional.of(at("2026-12-01T18:30").toInstant()), LocalScheduleCalculator.nextRunTime(
                Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, start, GMT_P08, true, now));
        assertEquals(Optional.of(at("2026-12-02T02:30").toInstant()), LocalScheduleCalculator.nextRunTime(
                Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, start, Global.Timezones.GMT_P00.toZoneId(),
                true, now));
        LocalIntervalTrigger utcTrigger = new LocalIntervalTrigger(
                start.atZone(Global.Timezones.GMT_P00.toZoneId()), 1, ChronoUnit.DAYS);
        SimpleTriggerContext context = new SimpleTriggerContext(Clock.fixed(now.toInstant(), TAIPEI));
        assertEquals(at("2026-12-02T02:30").toInstant(), utcTrigger.nextExecution(context));
    }

    @Test
    void describesSchedule() {
        assertEquals("每 1 天執行一次，從 2026-12-01 18:30:00 開始；啟動時強制執行", LocalScheduleCalculator.describe(
                Global.ScheduleType.INTERVAL, 1L, Global.TimeUnit.DAY, LocalDateTime.parse("2026-12-01T18:30"), true));
        assertEquals("延遲 30 分鐘後執行一次", LocalScheduleCalculator.describe(
                Global.ScheduleType.ONCE, 30L, Global.TimeUnit.MINUTE, null, false));
        assertEquals("僅在啟動時執行", LocalScheduleCalculator.describe(
                Global.ScheduleType.NONE, null, null, null, true));
    }

    @Test
    void intervalTriggerAlignsToStart() {
        ZonedDateTime start = at("2026-11-01T18:30");
        LocalIntervalTrigger trigger = new LocalIntervalTrigger(start, 1, ChronoUnit.DAYS);

        SimpleTriggerContext first = new SimpleTriggerContext(Clock.fixed(at("2026-12-01T10:00").toInstant(), TAIPEI));
        assertEquals(at("2026-12-01T18:30").toInstant(), trigger.nextExecution(first));

        // 正常執行完成後排到下一天
        Instant scheduled = at("2026-12-01T18:30").toInstant();
        SimpleTriggerContext normal = new SimpleTriggerContext();
        normal.update(scheduled, scheduled, scheduled.plusSeconds(3));
        assertEquals(at("2026-12-02T18:30").toInstant(), trigger.nextExecution(normal));

        // 時鐘提早觸發、完成時間仍早於預定時間時，以預定時間為準，不能重複執行
        SimpleTriggerContext early = new SimpleTriggerContext();
        early.update(scheduled, scheduled.minusMillis(10), scheduled.minusMillis(5));
        assertEquals(at("2026-12-02T18:30").toInstant(), trigger.nextExecution(early));
    }
}
