import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationParamPreviewTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.ParamSetting;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;
import com.lsb.listProjectBackend.entity.dynamic.spider.UpdateControl;
import com.lsb.listProjectBackend.mapper.spider.SpiderPaginationMapper;
import com.lsb.listProjectBackend.repository.dynamic.spider.SpiderPaginationRepository;
import com.lsb.listProjectBackend.service.spider.SpiderPaginationDataService;
import com.lsb.listProjectBackend.service.spider.SpiderPaginationParameterService;
import com.lsb.listProjectBackend.service.spider.SpiderPaginationServiceImpl;
import com.lsb.listProjectBackend.service.spider.SpiderPaginationUpdatePolicy;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SpiderPaginationPreviewParamsTest {
    private final SpiderPaginationDataService data = mock(SpiderPaginationDataService.class);
    private final SpiderPaginationServiceImpl service = new SpiderPaginationServiceImpl(
            mock(SpiderPaginationRepository.class), mock(SpiderPaginationMapper.class),
            new SpiderPaginationParameterService(), data, new SpiderPaginationUpdatePolicy());

    private SpiderPaginationConfig config() {
        var config = new SpiderPaginationConfig();
        config.setGroupIdTemplate("anime-{{$.year}}");
        config.setStartUrl("https://example.test/{{$.year}}");
        var year = new ParamSetting();
        year.setParamKey("year");
        year.setType(Global.ParamType.STATIC_LIST);
        year.setStaticList(List.of("2024", "2025", "2026"));
        config.setParamSettings(List.of(year));
        var control = new UpdateControl();
        control.setUpdateIntervalMode(Global.UpdateIntervalMode.FIXED);
        control.setUpdateInterval(1);
        control.setUpdateIntervalUnit(Global.TimeUnit.DAY);
        config.setUpdateControl(control);
        return config;
    }

    private SpiderPaginationDataTO record(String groupId, String dataId, LocalDateTime lastSuccessTime) {
        return new SpiderPaginationDataTO("test", groupId, dataId, Map.of(), null, null, lastSuccessTime);
    }

    @Test
    void computesUpdateControlPerGroupWithOneQuery() {
        LocalDateTime recent = LocalDateTime.now().minusHours(1);
        LocalDateTime old = LocalDateTime.now().minusDays(2);
        when(data.getBySpiderPaginationId("test")).thenReturn(List.of(
                // 2024：間隔已到
                record("anime-2024", "a", old),
                // 2025：最晚的成功時間仍在間隔內；已下架的舊資料保留較早的時間
                record("anime-2025", "a", recent),
                record("anime-2025", "stale", old),
                // 2026：上次成功之後有一筆失敗（updatedTime 為 null，視為失敗發生在之後）
                record("anime-2026", "a", recent),
                record("anime-2026", "b", null)));

        List<SpiderPaginationParamPreviewTO> result = service.previewParams(
                new SpiderPaginationTO("test", config(), null, null));

        assertEquals(List.of("anime-2024", "anime-2025", "anime-2026"),
                result.stream().map(SpiderPaginationParamPreviewTO::groupId).toList());
        assertEquals("https://example.test/2025", result.get(1).startUrl());
        assertEquals(old, result.get(0).lastSuccessTime());
        assertTrue(result.get(0).willUpdate());
        assertEquals(recent, result.get(1).lastSuccessTime());
        assertFalse(result.get(1).willUpdate());
        assertNull(result.get(2).lastSuccessTime());
        assertTrue(result.get(2).willUpdate());
        assertEquals(old.plusDays(1), result.get(0).nextUpdateTime());
        assertEquals(recent.plusDays(1), result.get(1).nextUpdateTime());
        assertNull(result.get(2).nextUpdateTime());
        verify(data, times(1)).getBySpiderPaginationId("test");
    }

    @Test
    void unsavedConfigTreatsAllGroupsAsNew() {
        List<SpiderPaginationParamPreviewTO> result = service.previewParams(
                new SpiderPaginationTO(null, config(), null, null));

        assertEquals(3, result.size());
        assertTrue(result.stream().allMatch(item -> item.willUpdate() && item.lastSuccessTime() == null));
        verify(data, never()).getBySpiderPaginationId(anyString());
    }

    @Test
    void nextUpdateTimeIsNullWhenDeadlineBlocksFurtherUpdates() {
        LocalDateTime recent = LocalDateTime.now().minusHours(1);
        var config = config();
        config.getUpdateControl().setLastUpdateMode(Global.LastUpdateMode.FIXED);
        // 截止時間在間隔到期之前，之後不會再更新
        config.getUpdateControl().setLastUpdateDate(LocalDateTime.now().plusHours(1));
        when(data.getBySpiderPaginationId("test")).thenReturn(List.of(record("anime-2024", "a", recent)));

        var first = service.previewParams(new SpiderPaginationTO("test", config, null, null)).getFirst();

        assertFalse(first.willUpdate());
        assertNull(first.nextUpdateTime());
    }

    @Test
    void invalidUpdateControlIsBadRequest() {
        var config = config();
        config.getUpdateControl().setUpdateInterval(0);
        when(data.getBySpiderPaginationId("test")).thenReturn(List.of(
                record("anime-2024", "a", LocalDateTime.now().minusDays(2))));

        assertThrows(LsbException.class, () -> service.previewParams(new SpiderPaginationTO("test", config, null, null)));
    }
}
