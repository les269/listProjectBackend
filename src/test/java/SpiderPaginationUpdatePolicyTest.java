import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.*;
import com.lsb.listProjectBackend.service.spider.SpiderPaginationUpdatePolicy;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpiderPaginationUpdatePolicyTest {
    private final SpiderPaginationUpdatePolicy policy = new SpiderPaginationUpdatePolicy();
    private final LocalDateTime now = LocalDateTime.of(2026, 11, 4, 12, 0);

    @Test
    void intervalBecomesDueAtExactBoundary() {
        var config = config();
        config.getUpdateControl().setUpdateIntervalMode(Global.UpdateIntervalMode.FIXED);
        config.getUpdateControl().setUpdateInterval(1);
        config.getUpdateControl().setUpdateIntervalUnit(Global.TimeUnit.DAY);
        assertFalse(policy.shouldUpdate(now.minusHours(23), config, Map.of(), now, false));
        assertTrue(policy.shouldUpdate(now.minusDays(1), config, Map.of(), now, false));
    }

    @Test
    void expiredDeadlineStillAllowsFirstFetchAndForce() {
        var config = config();
        config.getUpdateControl().setLastUpdateMode(Global.LastUpdateMode.FIXED);
        config.getUpdateControl().setLastUpdateDate(now.minusDays(1));
        assertFalse(policy.shouldUpdate(now.minusDays(2), config, Map.of(), now, false));
        assertTrue(policy.shouldUpdate(null, config, Map.of(), now, false));
        assertTrue(policy.shouldUpdate(now.minusDays(2), config, Map.of(), now, true));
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
        control.setLastUpdateParamKey("date");
        control.setUpdateIntervalMode(Global.UpdateIntervalMode.USE_PARAM);
        control.setUpdateIntervalParamKey("date");
        assertFalse(policy.shouldUpdate(now.minusDays(3), config,
                Map.of("date", "2026-11-03"), now, false));
        assertFalse(policy.shouldUpdate(now.minusDays(1), config,
                Map.of("date", "2026-11-05"), now, false));
        assertTrue(policy.shouldUpdate(now.minusDays(2), config,
                Map.of("date", "2026-11-05"), now, false));
    }

    @Test
    void groupLastSuccessTimeUsesLatestAndIgnoresStaleRecords() {
        LocalDateTime previous = now.minusDays(30);
        LocalDateTime latest = now.minusHours(1);
        // 已下架的舊資料保留較早的時間，不影響群組時間
        assertEquals(latest, policy.groupLastSuccessTime(List.of(
                record("stale", previous, previous), record("a", latest, latest))));
        // 上次成功之前失敗留下的 null 資料，之後沒再抓到，忽略
        assertEquals(latest, policy.groupLastSuccessTime(List.of(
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

    @Test
    void unresolvableDeadlineFormatIsIllegalArgument() {
        var config = config();
        var param = new ParamSetting();
        param.setParamKey("date");
        param.setType(Global.ParamType.TIME_RANGE);
        param.setTimeFormat("MM-dd");
        config.setParamSettings(List.of(param));
        config.getUpdateControl().setLastUpdateMode(Global.LastUpdateMode.USE_PARAM);
        config.getUpdateControl().setLastUpdateParamKey("date");
        assertThrows(IllegalArgumentException.class,
                () -> policy.shouldUpdate(now.minusDays(1), config, Map.of("date", "11-03"), now, false));
        param.setTimeFormat("yyyy-MM-dd");
        assertThrows(IllegalArgumentException.class,
                () -> policy.shouldUpdate(now.minusDays(1), config, Map.of("date", "not-a-date"), now, false));
    }

    private SpiderPaginationDataTO record(String dataId, LocalDateTime updatedTime, LocalDateTime lastSuccessTime) {
        return new SpiderPaginationDataTO("test", "group", dataId, Map.of(), null, updatedTime, lastSuccessTime);
    }

    @Test
    void noneDoesNotRestrictUpdates() {
        assertTrue(policy.shouldUpdate(now, config(), Map.of(), now, false));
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
