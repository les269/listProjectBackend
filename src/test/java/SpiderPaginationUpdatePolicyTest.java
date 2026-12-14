import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.*;
import com.lsb.listProjectBackend.service.spider.SpiderPaginationUpdatePolicy;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 測試中的 LocalDateTime 都是系統時區（台灣）的當地時間，呼叫 policy 前才轉成 UTC 時間點。 */
class SpiderPaginationUpdatePolicyTest {
    private static final ZoneId SYSTEM_ZONE = ZoneId.of("Asia/Taipei");
    private final SpiderPaginationUpdatePolicy policy = new SpiderPaginationUpdatePolicy();
    private final LocalDateTime now = LocalDateTime.of(2026, 11, 4, 12, 0);

    private static Instant instant(LocalDateTime localDateTime) {
        return localDateTime == null ? null : localDateTime.atZone(SYSTEM_ZONE).toInstant();
    }

    private boolean shouldUpdate(LocalDateTime lastSuccessTime, SpiderPaginationConfig config,
            Map<String, Object> params, LocalDateTime localNow, boolean force) {
        return policy.shouldUpdate(instant(lastSuccessTime), config, params, localNow.atZone(SYSTEM_ZONE), force);
    }

    @Test
    void deadlineIsComparedInSystemTimeZone() {
        // 台灣 2026-11-04 00:30 = UTC 2026-11-03 16:30；截止時間是台灣的 2026-11-04 00:00，已經過了
        var config = config();
        config.getUpdateControl().setLastUpdateMode(Global.LastUpdateMode.FIXED);
        config.getUpdateControl().setLastUpdateDate(LocalDateTime.of(2026, 11, 4, 0, 0));
        ZonedDateTime taipeiNow = ZonedDateTime.parse("2026-11-03T16:30:00Z").withZoneSameInstant(SYSTEM_ZONE);
        assertFalse(policy.shouldUpdate(Instant.parse("2026-11-01T00:00:00Z"), config, Map.of(), taipeiNow, false));
    }

    @Test
    void nextUpdateTimeIsReturnedAsInstant() {
        var config = config();
        config.getUpdateControl().setUpdateIntervalMode(Global.UpdateIntervalMode.FIXED);
        config.getUpdateControl().setUpdateInterval(1);
        config.getUpdateControl().setUpdateIntervalUnit(Global.TimeUnit.DAY);
        // 台灣 2026-11-04 00:30 成功，1 天後是台灣 2026-11-05 00:30 = UTC 2026-11-04 16:30
        assertEquals(Instant.parse("2026-11-04T16:30:00Z"), policy.nextUpdateTime(
                Instant.parse("2026-11-03T16:30:00Z"), config, Map.of(), now.atZone(SYSTEM_ZONE)));
    }

    @Test
    void intervalBecomesDueAtExactBoundary() {
        var config = config();
        config.getUpdateControl().setUpdateIntervalMode(Global.UpdateIntervalMode.FIXED);
        config.getUpdateControl().setUpdateInterval(1);
        config.getUpdateControl().setUpdateIntervalUnit(Global.TimeUnit.DAY);
        assertFalse(shouldUpdate(now.minusHours(23), config, Map.of(), now, false));
        assertTrue(shouldUpdate(now.minusDays(1), config, Map.of(), now, false));
    }

    @Test
    void expiredDeadlineStillAllowsFirstFetchAndForce() {
        var config = config();
        config.getUpdateControl().setLastUpdateMode(Global.LastUpdateMode.FIXED);
        config.getUpdateControl().setLastUpdateDate(now.minusDays(1));
        assertFalse(shouldUpdate(now.minusDays(2), config, Map.of(), now, false));
        assertTrue(shouldUpdate(null, config, Map.of(), now, false));
        assertTrue(shouldUpdate(now.minusDays(2), config, Map.of(), now, true));
    }

    @Test
    void usesTimeParameterValueForDeadlineAndStepForInterval() {
        var config = config();
        var param = new ParamSetting();
        param.setParamKey("date");
        param.setType(Global.ParamType.TIME_RANGE);
        param.setTimeFormat("yyyy-MM-dd");
        param.setTimeInterval(2);
        param.setTimeIntervalUnit(Global.TimeUnit.DAY);
        config.setParamSettings(List.of(param));
        var control = config.getUpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.USE_PARAM);
        control.setLastUpdateTemplate("{{$.date}}");
        control.setLastUpdateFormat("yyyy-MM-dd");
        control.setUpdateIntervalMode(Global.UpdateIntervalMode.USE_PARAM);
        control.setUpdateIntervalParamKey("date");
        assertFalse(shouldUpdate(now.minusDays(3), config,
                Map.of("date", "2026-11-03"), now, false));
        assertFalse(shouldUpdate(now.minusDays(1), config,
                Map.of("date", "2026-11-05"), now, false));
        assertTrue(shouldUpdate(now.minusDays(2), config,
                Map.of("date", "2026-11-05"), now, false));
    }

    @Test
    void groupLastSuccessTimeUsesLatestAndIgnoresStaleRecords() {
        LocalDateTime previous = now.minusDays(30);
        LocalDateTime latest = now.minusHours(1);
        // 已下架的舊資料保留較早的時間，不影響群組時間
        assertEquals(instant(latest), policy.groupLastSuccessTime(List.of(
                record("stale", previous, previous), record("a", latest, latest))));
        // 上次成功之前失敗留下的 null 資料，之後沒再抓到，忽略
        assertEquals(instant(latest), policy.groupLastSuccessTime(List.of(
                record("failedBefore", previous, null), record("a", latest, latest))));
    }

    @Test
    void groupLastSuccessTimeIsNullWhenFailedAfterLatestOrNeverSucceeded() {
        LocalDateTime latest = now.minusDays(2);
        assertNull(policy.groupLastSuccessTime(List.of(
                record("a", latest, latest), record("failedAfter", now.minusDays(1), null))));
        assertNull(policy.groupLastSuccessTime(List.of(
                record("a", latest, latest), record("unknownUpdate", null, null))));
        assertNull(policy.groupLastSuccessTime(List.of(record("a", latest, null))));
        assertNull(policy.groupLastSuccessTime(List.of()));
    }

    private SpiderPaginationDataTO record(String dataId, LocalDateTime updatedTime, LocalDateTime lastSuccessTime) {
        return new SpiderPaginationDataTO("test", "group", dataId, Map.of(), null, instant(updatedTime),
                instant(lastSuccessTime));
    }

    @Test
    void templateFormatAndOffsetBuildDeadlineFromYearParameter() {
        var config = deadlineConfig("{{$.year}}-12-31 23:59:59.999", "yyyy-MM-dd HH:mm:ss.SSS");
        config.getUpdateControl().setLastUpdateOffset(2);
        config.getUpdateControl().setLastUpdateOffsetUnit(Global.TimeUnit.MONTH);
        Map<String, Object> params = Map.of("year", "2025");
        LocalDateTime deadline = LocalDateTime.of(2026, 2, 28, 23, 59, 59, 999_000_000);
        assertTrue(shouldUpdate(deadline.minusDays(1), config, params, deadline, false));
        assertFalse(shouldUpdate(deadline.minusDays(1), config, params, deadline.plusNanos(1), false));
    }

    @Test
    void templateCombinesParametersAndMissingFieldsDefault() {
        // 年、月分成兩個參數；不限 TIME_RANGE
        var config = deadlineConfig("{{$.year}}/{{$.month}}", "yyyy/MM");
        config.getUpdateControl().setLastUpdateOffset(-1);
        config.getUpdateControl().setLastUpdateOffsetUnit(Global.TimeUnit.DAY);
        Map<String, Object> params = Map.of("year", "2025", "month", "06");
        // 2025-06-01 00:00 往前 1 天
        LocalDateTime deadline = LocalDateTime.of(2025, 5, 31, 0, 0);
        assertTrue(shouldUpdate(deadline.minusDays(1), config, params, deadline, false));
        assertFalse(shouldUpdate(deadline.minusDays(1), config, params, deadline.plusNanos(1), false));
    }

    @Test
    void dayBeyondMonthEndIsAdjustedToLastDay() {
        var config = deadlineConfig("{{$.year}}-02-31", "yyyy-MM-dd");
        LocalDateTime deadline = LocalDateTime.of(2025, 2, 28, 0, 0);
        assertFalse(shouldUpdate(deadline.minusDays(1), config, Map.of("year", "2025"), deadline.plusNanos(1),
                false));
        assertTrue(shouldUpdate(deadline.minusDays(1), config, Map.of("year", "2025"), deadline, false));
    }

    @Test
    void invalidDeadlineSettingsAreIllegalArgument() {
        Map<String, Object> params = Map.of("year", "2025");
        LocalDateTime lastSuccessTime = now.minusDays(1);
        // 範本或格式未填
        assertThrows(IllegalArgumentException.class, () -> shouldUpdate(lastSuccessTime,
                deadlineConfig(null, "yyyy"), params, now, false));
        assertThrows(IllegalArgumentException.class, () -> shouldUpdate(lastSuccessTime,
                deadlineConfig("{{$.year}}", null), params, now, false));
        // 範本參照不存在的參數
        assertThrows(IllegalArgumentException.class, () -> shouldUpdate(lastSuccessTime,
                deadlineConfig("{{$.missing}}", "yyyy"), params, now, false));
        // 格式缺少年份
        assertThrows(IllegalArgumentException.class, () -> shouldUpdate(lastSuccessTime,
                deadlineConfig("12-31", "MM-dd"), params, now, false));
        // 格式本身不合法
        assertThrows(IllegalArgumentException.class, () -> shouldUpdate(lastSuccessTime,
                deadlineConfig("{{$.year}}", "yyyy{"), params, now, false));
        // 有偏移量但沒有單位
        var config = deadlineConfig("{{$.year}}", "yyyy");
        config.getUpdateControl().setLastUpdateOffset(2);
        assertThrows(IllegalArgumentException.class,
                () -> shouldUpdate(lastSuccessTime, config, params, now, false));
    }

    @Test
    void storedJsonWithRemovedLastUpdateParamKeyStillDeserializes() throws Exception {
        try (var jsonb = jakarta.json.bind.JsonbBuilder.create()) {
            var control = jsonb.fromJson(
                    "{\"lastUpdateMode\":\"USE_PARAM\",\"lastUpdateParamKey\":\"year\"}", UpdateControl.class);
            assertEquals(Global.LastUpdateMode.USE_PARAM, control.getLastUpdateMode());
        }
    }

    private SpiderPaginationConfig deadlineConfig(String template, String format) {
        var config = config();
        config.getUpdateControl().setLastUpdateMode(Global.LastUpdateMode.USE_PARAM);
        config.getUpdateControl().setLastUpdateTemplate(template);
        config.getUpdateControl().setLastUpdateFormat(format);
        return config;
    }

    @Test
    void noneDoesNotRestrictUpdates() {
        assertTrue(shouldUpdate(now, config(), Map.of(), now, false));
    }

    private SpiderPaginationConfig config() {
        var config = new SpiderPaginationConfig();
        var control = new UpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.NONE);
        control.setUpdateIntervalMode(Global.UpdateIntervalMode.NONE);
        config.setUpdateControl(control);
        return config;
    }

}
