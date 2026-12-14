import com.jayway.jsonpath.DocumentContext;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionRule;
import com.lsb.listProjectBackend.entity.dynamic.spider.ParamSetting;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationDataPK;
import com.lsb.listProjectBackend.service.common.CookieListService;
import com.lsb.listProjectBackend.service.common.HeadersService;
import com.lsb.listProjectBackend.service.common.HostCredentialService;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.service.spider.*;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import com.lsb.listProjectBackend.entity.dynamic.spider.UpdateControl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SpiderPaginationExecutionServiceTest {
    private final SpiderPaginationService configs = mock(SpiderPaginationService.class);
    private final SpiderPaginationDataService data = mock(SpiderPaginationDataService.class);
    private final SpiderExecutionService requests = mock(SpiderExecutionService.class);
    private final Map<List<String>, SpiderPaginationDataTO> stored = new HashMap<>();
    private final SpiderPaginationExecutionService service = new SpiderPaginationExecutionService(configs, data,
            new SpiderPaginationParameterService(), requests, mock(HeadersService.class), mock(CookieListService.class),
            new SpiderPaginationUpdatePolicy(), mock(HostCredentialService.class), mock(NotificationService.class),
            systemTimeZone(Global.Timezones.ASIA_TAIPEI));

    private static SettingService systemTimeZone(Global.Timezones timezone) {
        SettingService settingService = mock(SettingService.class);
        when(settingService.getSystemTimeZone()).thenReturn(timezone);
        return settingService;
    }

    private SpiderPaginationConfig configure() {
        var config = new SpiderPaginationConfig();
        config.setGroupIdTemplate("anime-2026");
        config.setItemRuleKey("items");
        config.setItemIdPath("id");
        config.setStartUrl("https://example.test/page/1");
        config.setNextPageUrlKey("next");
        config.setExtractionRuleMode(Global.ExtractionRuleMode.JSON_PATH);
        var itemsRule = new ExtractionRule();
        itemsRule.setKey("items");
        config.setExtractionRuleList(List.of(itemsRule));
        config.setRequestIntervalMs(100L);
        var parameter = new ParamSetting();
        parameter.setParamKey("year");
        parameter.setType(Global.ParamType.STATIC_LIST);
        parameter.setStaticList(List.of("2026"));
        config.setParamSettings(new java.util.ArrayList<>(List.of(parameter)));
        when(configs.getById("test")).thenReturn(new SpiderPaginationTO("test", config, null, null));
        when(data.getById(anyString(), anyString(), anyString())).thenAnswer(call -> stored.get(
                List.of(call.getArgument(0), call.getArgument(1), call.getArgument(2))));
        when(data.getBySpiderPaginationId(anyString())).thenAnswer(call -> stored.values().stream()
                .filter(record -> record.spiderPaginationId().equals(call.getArgument(0))).toList());
        doAnswer(call -> {
            List<SpiderPaginationDataTO> records = call.getArgument(0);
            records.forEach(record -> stored.put(
                    List.of(record.spiderPaginationId(), record.groupId(), record.dataId()), record));
            return records;
        }).when(data).updateAll(anyList());
        doAnswer(call -> {
            List<SpiderPaginationDataPK> obsoleteIds = call.getArgument(1);
            obsoleteIds.forEach(id -> stored.remove(List.of(id.getSpiderPaginationId(), id.getGroupId(), id.getDataId())));
            List<SpiderPaginationDataTO> records = call.getArgument(0);
            records.forEach(record -> stored.put(
                    List.of(record.spiderPaginationId(), record.groupId(), record.dataId()), record));
            return records;
        }).when(data).synchronize(anyList(), anyList());
        return config;
    }

    private void addOldRecord(String paginationId, String groupId) {
        Instant time = Instant.now().minus(2, ChronoUnit.DAYS);
        stored.put(List.of(paginationId, groupId, "old"), new SpiderPaginationDataTO(
                paginationId, groupId, "old", Map.of("id", "old"), time, time, time));
    }

    @Test
    void omittedOrNullRetainHistoryKeepsOldRecords() throws Exception {
        var config = configure();
        assertTrue(config.isRetainHistory());
        addOldRecord("test", "anime-2026");
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "new")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        service.execute("test");
        assertTrue(stored.containsKey(List.of("test", "anime-2026", "old")));
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        assertTrue(mapper.readValue("{}", SpiderPaginationConfig.class).isRetainHistory());
        assertTrue(mapper.readValue("{\"retainHistory\":null}", SpiderPaginationConfig.class).isRetainHistory());
        assertFalse(mapper.readValue("{\"retainHistory\":false}", SpiderPaginationConfig.class).isRetainHistory());
        service.execute("test");
        assertTrue(stored.containsKey(List.of("test", "anime-2026", "old")));
        verify(data, never()).synchronize(anyList(), anyList());
    }

    @Test
    void synchronizationRemovesOnlyObsoleteRecordsInCompletedGroup() throws Exception {
        var config = configure();
        config.setRetainHistory(false);
        addOldRecord("test", "anime-2026");
        addOldRecord("test", "another-group");
        addOldRecord("another-pagination", "anime-2026");
        doAnswer(call -> {
            verify(data, never()).synchronize(anyList(), anyList());
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "new")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        assertEquals("new", service.execute("test").getFirst().dataId());
        assertFalse(stored.containsKey(List.of("test", "anime-2026", "old")));
        assertTrue(stored.containsKey(List.of("test", "another-group", "old")));
        assertTrue(stored.containsKey(List.of("another-pagination", "anime-2026", "old")));
        verify(data).synchronize(anyList(), eq(List.of(new SpiderPaginationDataPK("test", "anime-2026", "old"))));
        verify(data, never()).updateAll(anyList());
    }

    @Test
    void synchronizationPreservesSkippedGroups() throws Exception {
        var config = configure();
        config.setRetainHistory(false);
        var control = new UpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.FIXED);
        control.setLastUpdateDate(LocalDateTime.now().minusDays(1));
        config.setUpdateControl(control);
        addOldRecord("test", "anime-2026");

        assertTrue(service.execute("test").isEmpty());
        assertTrue(stored.containsKey(List.of("test", "anime-2026", "old")));
        verify(requests).loadReplaceValueMaps(anyList(), anyList(), anyList());
        verifyNoMoreInteractions(requests);
        verify(data, never()).synchronize(anyList(), anyList());
    }

    @Test
    void synchronizationPreservesOldRecordsWhenLaterPageFails() throws Exception {
        var config = configure();
        config.setRetainHistory(false);
        addOldRecord("test", "anime-2026");
        doAnswer(call -> {
            if (call.<String>getArgument(0).endsWith("/2")) {
                throw new IllegalStateException("request failed");
            }
            var result = call.<DocumentContext>getArgument(5);
            result.put("$", "items", List.of(Map.of("id", "new")));
            result.put("$", "next", "https://example.test/page/2");
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        assertThrows(IllegalStateException.class, () -> service.execute("test"));
        assertTrue(stored.containsKey(List.of("test", "anime-2026", "old")));
        assertNull(stored.get(List.of("test", "anime-2026", "new")).lastSuccessTime());
        verify(data).synchronize(anyList(), eq(List.of()));
    }

    @Test
    void collectsPagesAndSavesOnceAfterRequestsFinish() throws Exception {
        configure();
        doAnswer(call -> {
            verify(data, never()).updateAll(anyList());
            verify(data, never()).update(any());
            verify(data, never()).getById(anyString(), anyString(), anyString());
            verify(data, times(1)).getBySpiderPaginationId("test");
            String url = call.getArgument(0);
            DocumentContext result = call.getArgument(5);
            result.put("$", "items", List.of(Map.of("id", url.endsWith("/1") ? "a" : "b", "title", "complete extracted data")));
            if (url.endsWith("/1")) result.put("$", "next", "https://example.test/page/2");
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        var result = service.execute("test");
        assertEquals(List.of("a", "b"), result.stream().map(SpiderPaginationDataTO::dataId).toList());
        assertEquals("complete extracted data", result.getFirst().data().get("title"));
        assertNotNull(result.getFirst().lastSuccessTime());
        verify(data, times(1)).updateAll(anyList());
        verify(requests).executeRequest(eq("https://example.test/page/1"), any(), anyList(), any(), any(), any(), isNull(), anyList(), anyMap(), anyMap());
        verify(requests).executeRequest(eq("https://example.test/page/2"), any(), anyList(), any(), any(), any(), eq(100L), anyList(), anyMap(), anyMap());
    }

    @Test
    void sameDataIdCanBeStoredInDifferentParameterGroups() throws Exception {
        var config = configure();
        config.setGroupIdTemplate("anime-{{$.year}}");
        var year = new ParamSetting();
        year.setParamKey("year");
        year.setType(Global.ParamType.STATIC_LIST);
        year.setStaticList(List.of("2025", "2026"));
        config.setParamSettings(new java.util.ArrayList<>(List.of(year)));
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "same-id")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        assertEquals(2, service.execute("test").size());
        assertEquals(2, stored.size());
        verify(data, times(1)).getBySpiderPaginationId("test");
        verify(data, times(1)).updateAll(anyList());
        verify(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), isNull(), anyList(), anyMap(), anyMap());
        verify(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), eq(100L), anyList(), anyMap(), anyMap());
    }

    @Test
    void repeatedUrlFailsWithoutDeletingSuccessfulPages() throws Exception {
        configure();
        doAnswer(call -> {
            var result = call.<DocumentContext>getArgument(5);
            result.put("$", "items", List.of(Map.of("id", "a")));
            result.put("$", "next", "https://example.test/page/1");
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        assertThrows(Exception.class, () -> service.execute("test"));
        assertEquals(1, stored.size());
        assertNull(stored.values().iterator().next().lastSuccessTime());
        verify(data, times(1)).updateAll(anyList());
        verify(data, never()).deleteBySpiderPaginationId(anyString());
    }

    private void answerItems(Object items) throws Exception {
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", items);
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void eachItemBecomesOneRecordAndDuplicateIdsKeepFirst() throws Exception {
        configure().setItemIdPath("$.meta.id");
        answerItems(List.of(
                Map.of("meta", Map.of("id", 17754), "name", "#Compass 2.0", "url", "https://anidb.net/anime/17754"),
                Map.of("meta", Map.of("id", 2), "name", "second"),
                Map.of("meta", Map.of("id", 17754), "name", "duplicate")));

        var result = service.execute("test");

        assertEquals(List.of("17754", "2"), result.stream().map(SpiderPaginationDataTO::dataId).toList());
        assertEquals("#Compass 2.0", result.getFirst().data().get("name"));
        assertEquals("https://anidb.net/anime/17754", result.getFirst().data().get("url"));
        assertFalse(result.getFirst().data().containsKey("next"));
    }

    @Test
    void scalarItemsUseThemselvesAsIdWhenIdPathIsBlank() throws Exception {
        configure().setItemIdPath("");
        answerItems(List.of("https://example.test/a", "https://example.test/b"));

        var result = service.execute("test");

        assertEquals(List.of("https://example.test/a", "https://example.test/b"),
                result.stream().map(SpiderPaginationDataTO::dataId).toList());
        assertEquals(Map.of("items", "https://example.test/a"), result.getFirst().data());
    }

    @Test
    void nextPageUrlListIsUnwrappedAndEmptyListStops() throws Exception {
        configure();
        doAnswer(call -> {
            DocumentContext result = call.getArgument(5);
            boolean first = call.<String>getArgument(0).endsWith("/1");
            result.put("$", "items", List.of(Map.of("id", first ? "a" : "b")));
            result.put("$", "next", first ? List.of("https://example.test/page/2") : List.of());
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        assertEquals(List.of("a", "b"), service.execute("test").stream().map(SpiderPaginationDataTO::dataId).toList());
        verify(requests, times(2)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void multipleNextPageUrlsFail() throws Exception {
        configure();
        doAnswer(call -> {
            DocumentContext result = call.getArgument(5);
            result.put("$", "items", List.of(Map.of("id", "a")));
            result.put("$", "next", List.of("https://example.test/page/2", "https://example.test/page/3"));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        assertThrows(Exception.class, () -> service.execute("test"));
        verify(requests, times(1)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void singleObjectIsOneItemAndMissingItemsMeansEmptyPage() throws Exception {
        configure();
        doAnswer(call -> {
            DocumentContext result = call.getArgument(5);
            if (call.<String>getArgument(0).endsWith("/1")) {
                result.put("$", "items", Map.of("id", "only"));
                result.put("$", "next", "https://example.test/page/2");
            }
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        assertEquals(List.of("only"), service.execute("test").stream().map(SpiderPaginationDataTO::dataId).toList());
        verify(requests, times(2)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void ruleKeyMustExistInExtractionRules() throws Exception {
        configure().setItemRuleKey("unknown");
        assertThrows(Exception.class, () -> service.execute("test"));
        verify(requests, never()).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void missingDataIdDoesNotWriteAnything() throws Exception {
        configure();
        answerItems(List.of(Map.of("id", "a"), Map.of("name", "no id")));
        assertThrows(Exception.class, () -> service.execute("test"));
        verify(data, never()).update(any());
        verify(data, never()).updateAll(anyList());
    }

    @Test
    void expiredRecordIsPreservedUnlessForced() throws Exception {
        var config = configure();
        var control = new UpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.FIXED);
        control.setLastUpdateDate(LocalDateTime.now().minusDays(1));
        config.setUpdateControl(control);
        var oldTime = Instant.now().minus(2, ChronoUnit.DAYS);
        var old = new SpiderPaginationDataTO("test", "anime-2026", "a", Map.of("id", "a", "title", "old"),
                oldTime, oldTime, oldTime);
        stored.put(List.of("test", "anime-2026", "a"), old);
        doAnswer(call -> {
            var result = call.<DocumentContext>getArgument(5);
            result.put("$", "items", List.of(Map.of("id", "a", "title", "new")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        assertTrue(service.execute("test").isEmpty());
        assertEquals(old, stored.get(List.of("test", "anime-2026", "a")));
        verify(requests).loadReplaceValueMaps(anyList(), anyList(), anyList());
        verifyNoMoreInteractions(requests);
        var updated = service.execute("test", true).getFirst();
        assertEquals("new", updated.data().get("title"));
        assertEquals(oldTime, updated.createdTime());
        assertTrue(updated.lastSuccessTime().isAfter(oldTime));
    }

    @Test
    void failedGroupRetriesEvenWhenDeadlineHasPassed() throws Exception {
        var config = configure();
        var control = new UpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.FIXED);
        control.setLastUpdateDate(LocalDateTime.now().minusDays(1));
        config.setUpdateControl(control);
        var oldTime = Instant.now().minus(2, ChronoUnit.DAYS);
        var old = new SpiderPaginationDataTO("test", "anime-2026", "a", Map.of("id", "a"),
                oldTime, oldTime, null);
        stored.put(List.of("test", "anime-2026", "a"), old);
        doAnswer(call -> {
            var result = call.<DocumentContext>getArgument(5);
            boolean first = call.<String>getArgument(0).endsWith("/1");
            result.put("$", "items", List.of(Map.of("id", first ? "a" : "b")));
            if (first) result.put("$", "next", "https://example.test/page/2");
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        assertEquals(List.of("a", "b"), service.execute("test").stream().map(SpiderPaginationDataTO::dataId).toList());
        assertNotNull(stored.get(List.of("test", "anime-2026", "a")).lastSuccessTime());
    }

    @Test
    void forceRefreshesAllGroupsForPaginationId() throws Exception {
        var config = configure();
        config.setGroupIdTemplate("anime-{{$.year}}");
        config.getParamSettings().getFirst().setStaticList(List.of("2025", "2026"));
        var control = new UpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.FIXED);
        control.setLastUpdateDate(LocalDateTime.now().minusDays(1));
        config.setUpdateControl(control);
        Instant oldTime = Instant.now().minus(2, ChronoUnit.DAYS);
        for (String year : List.of("2025", "2026")) {
            String group = "anime-" + year;
            stored.put(List.of("test", group, "a"), new SpiderPaginationDataTO("test", group, "a",
                    Map.of("id", "a"), oldTime, oldTime, oldTime));
        }
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "a")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        assertTrue(service.execute("test").isEmpty());
        verify(requests).loadReplaceValueMaps(anyList(), anyList(), anyList());
        verifyNoMoreInteractions(requests);
        assertEquals(List.of("anime-2025", "anime-2026"), service.execute("test", true).stream()
                .map(SpiderPaginationDataTO::groupId).toList());
        verify(requests, times(2)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void targetGroupOnlyRefreshesThatGroup() throws Exception {
        var config = configure();
        config.setGroupIdTemplate("anime-{{$.year}}");
        config.setStartUrl("https://example.test/{{$.year}}");
        config.setRetainHistory(false);
        config.getParamSettings().getFirst().setStaticList(List.of("2025", "2026"));
        addOldRecord("test", "anime-2025");
        addOldRecord("test", "anime-2026");
        when(data.getBySpiderPaginationIdAndGroupId(anyString(), anyString())).thenAnswer(call -> stored.values()
                .stream().filter(record -> record.spiderPaginationId().equals(call.getArgument(0))
                        && record.groupId().equals(call.getArgument(1)))
                .toList());
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "new")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());

        var result = service.execute("test", false, "anime-2026");

        assertEquals(List.of("anime-2026"), result.stream().map(SpiderPaginationDataTO::groupId).toList());
        verify(requests).executeRequest(eq("https://example.test/2026"), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(requests, times(1)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(data, never()).getBySpiderPaginationId(anyString());
        // 只清理指定組的舊資料，其他組保留
        assertFalse(stored.containsKey(List.of("test", "anime-2026", "old")));
        assertTrue(stored.containsKey(List.of("test", "anime-2025", "old")));
    }

    @Test
    void targetGroupNoLongerGeneratedFailsWithoutRequests() throws Exception {
        var config = configure();
        config.setGroupIdTemplate("anime-{{$.year}}");

        assertThrows(LsbException.class, () -> service.execute("test", true, "anime-2020"));
        verify(requests, never()).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(data, never()).updateAll(anyList());
        verify(data, never()).synchronize(anyList(), anyList());
    }

    private SpiderPaginationConfig configureYears(String... years) throws Exception {
        var config = configure();
        config.setGroupIdTemplate("anime-{{$.year}}");
        config.setStartUrl("https://example.test/{{$.year}}");
        config.setRetainHistory(false);
        config.getParamSettings().getFirst().setStaticList(List.of(years));
        when(data.getBySpiderPaginationIdAndGroupIds(anyString(), anyList())).thenAnswer(call -> stored.values()
                .stream().filter(record -> record.spiderPaginationId().equals(call.getArgument(0))
                        && call.<List<String>>getArgument(1).contains(record.groupId()))
                .toList());
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "new")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        return config;
    }

    @Test
    void targetGroupsOnlyRefreshGeneratedGroupsAndSkipMissingOnes() throws Exception {
        configureYears("2024", "2025", "2026");
        addOldRecord("test", "anime-2024");
        addOldRecord("test", "anime-2026");

        var result = service.executeGroups("test", false, List.of("anime-2026", "anime-none", "anime-2025"));

        assertEquals(List.of("anime-2025", "anime-2026"), result.stream().map(SpiderPaginationDataTO::groupId).toList());
        verify(requests).executeRequest(eq("https://example.test/2025"), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(requests).executeRequest(eq("https://example.test/2026"), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(requests, times(2)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(data).getBySpiderPaginationIdAndGroupIds("test", List.of("anime-2025", "anime-2026"));
        verify(data, never()).getBySpiderPaginationId(anyString());
        // 只清理指定組的舊資料，其他組保留
        assertFalse(stored.containsKey(List.of("test", "anime-2026", "old")));
        assertTrue(stored.containsKey(List.of("test", "anime-2024", "old")));
    }

    @Test
    void targetGroupsNotGeneratedSendNoRequestsAndDoNotFail() throws Exception {
        configureYears("2026");

        assertTrue(service.executeGroups("test", false, List.of("anime-2020")).isEmpty());

        verify(requests, never()).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        verify(data, never()).getBySpiderPaginationIdAndGroupIds(anyString(), anyList());
        verify(data, never()).updateAll(anyList());
        verify(data, never()).synchronize(anyList(), anyList());
    }

    @Test
    void nullTargetGroupsRunAllGroups() throws Exception {
        configureYears("2025", "2026");

        assertEquals(List.of("anime-2025", "anime-2026"), service.executeGroups("test", false, null).stream()
                .map(SpiderPaginationDataTO::groupId).toList());
        verify(data).getBySpiderPaginationId("test");
    }

    @Test
    void targetGroupsFollowUpdateControl() throws Exception {
        var config = configureYears("2026");
        var control = new UpdateControl();
        control.setLastUpdateMode(Global.LastUpdateMode.FIXED);
        control.setLastUpdateDate(LocalDateTime.now().minusDays(1));
        config.setUpdateControl(control);
        assertEquals(1, service.executeGroups("test", false, List.of("anime-2026")).size());

        assertTrue(service.executeGroups("test", false, List.of("anime-2026")).isEmpty());
        verify(requests, times(1)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
    }

    @Test
    void separateExecutionsEachStartWithoutWaiting() throws Exception {
        configure();
        doAnswer(call -> {
            call.<DocumentContext>getArgument(5).put("$", "items", List.of(Map.of("id", "a")));
            return null;
        }).when(requests).executeRequest(anyString(), any(), anyList(), any(), any(), any(), nullable(Long.class), anyList(), anyMap(), anyMap());
        service.execute("test");
        service.execute("test");
        verify(requests, times(2)).executeRequest(anyString(), any(), anyList(), any(), any(), any(), isNull(), anyList(), anyMap(), anyMap());
    }
}
