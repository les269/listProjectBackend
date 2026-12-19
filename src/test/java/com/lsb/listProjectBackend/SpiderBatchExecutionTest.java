package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.domain.spider.*;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderItemSetting;
import com.lsb.listProjectBackend.service.common.CookieListService;
import com.lsb.listProjectBackend.service.common.HeadersService;
import com.lsb.listProjectBackend.service.common.HostCredentialService;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.service.spider.*;
import com.lsb.listProjectBackend.utils.Global;
import org.jsoup.HttpStatusException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SpiderBatchExecutionTest {
    private final SpiderConfigService configs = mock(SpiderConfigService.class);
    private final SpiderItemService items = mock(SpiderItemService.class);
    private final CookieListService cookies = mock(CookieListService.class);
    private final HeadersService headers = mock(HeadersService.class);
    private final SpiderExecutionService execution = mock(SpiderExecutionService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final SpiderServiceImpl service = new SpiderServiceImpl(configs, items, cookies, execution, headers, null,
            mock(HostCredentialService.class), notifications);

    @BeforeEach
    void setup() {
        when(configs.getById("detail")).thenReturn(new SpiderConfigTO("detail", "", 1, null, false, null, 15L));
        var setting = new SpiderItemSetting();
        setting.setUrl("https://example.test/{{$[0]}}");
        setting.setUrlType(Global.SpiderUrlType.BY_PRIME_KEY);
        setting.setMode(Global.ExtractionRuleMode.SELECT);
        setting.setExtractionRuleList(List.of());
        when(items.getBySpiderId("detail")).thenReturn(List.of(new SpiderItemTO("item", "", setting, null)));
        when(cookies.getMapByRefIdsAndType(anyList(), any())).thenReturn(Map.of());
        when(headers.getMapByRefIdsAndType(anyList(), any())).thenReturn(Map.of());
    }

    @Test
    void loadsAllDatabaseSettingsBeforeExecutingMultipleUrls() throws Exception {
        var results = service.executeBatch("detail", List.of(
                new SpiderReqTO("detail", "https://example.test/one", null),
                new SpiderReqTO("detail", "https://example.test/two", null)));

        assertEquals(List.of("{}", "{}"), results.results());
        var order = inOrder(configs, items, cookies, headers, execution);
        order.verify(configs).getById("detail");
        order.verify(items).getBySpiderId("detail");
        order.verify(cookies).getMapByRefIdsAndType(List.of("item"), Global.CookieListMapType.SPIDER);
        order.verify(headers).getMapByRefIdsAndType(List.of("item"), Global.HeadersMapType.SPIDER);
        order.verify(execution).loadReplaceValueMaps(anyList(), anyList(), anyList());
        order.verify(execution).executeRequest(eq("https://example.test/one"), any(), anyList(), isNull(),
                isNull(), any(), isNull(), anyList(), anyMap(), anyMap());
        order.verify(execution).waitForRequestInterval(15L);
        order.verify(execution).executeRequest(eq("https://example.test/two"), any(), anyList(), isNull(),
                isNull(), any(), isNull(), anyList(), anyMap(), anyMap());
        verifyNoMoreInteractions(configs, items, cookies, headers, execution);
    }

    @Test
    void substitutesPrimeKeysForEveryRequestWithoutReloadingSettings() throws Exception {
        service.executeBatch("detail", List.of(new SpiderReqTO("detail", null, List.of("one")),
                new SpiderReqTO("detail", null, List.of("two"))));
        verify(execution).executeRequest(eq("https://example.test/one"), any(), anyList(), isNull(),
                isNull(), any(), isNull(), eq(List.of("one")), anyMap(), anyMap());
        verify(execution).executeRequest(eq("https://example.test/two"), any(), anyList(), isNull(),
                isNull(), any(), isNull(), eq(List.of("two")), anyMap(), anyMap());
        verify(configs).getById("detail");
        verify(items).getBySpiderId("detail");
        verifyNoMoreInteractions(configs, items);
    }

    @Test
    void failedUrlReturnsAnEmptyResultAndDoesNotShiftLaterBatchResults() throws Exception {
        doThrow(new IllegalArgumentException("Malformed URL"))
                .when(execution).executeRequest(eq("{{$.workno}}?locale=zh_TW"), any(), anyList(),
                        any(), any(), any(), any(), anyList(), anyMap(), anyMap());
        doAnswer(invocation -> {
            com.jayway.jsonpath.DocumentContext result = invocation.getArgument(5);
            result.put("$", "title", "success");
            return null;
        }).when(execution).executeRequest(eq("https://example.test/two"), any(), anyList(),
                any(), any(), any(), any(), anyList(), anyMap(), anyMap());

        var results = service.executeBatch("detail", List.of(
                new SpiderReqTO("detail", "{{$.workno}}?locale=zh_TW", null),
                new SpiderReqTO("detail", "https://example.test/two", null)));

        assertEquals(List.of("{}", "{\"title\":\"success\"}"), results.results());
        assertEquals(Set.of(0), results.noDataIndexes());
        assertNull(results.stopReason());
    }

    @Test
    void challengeStopsTheBatchAndReturnsCompletedResults() throws Exception {
        doAnswer(invocation -> {
            com.jayway.jsonpath.DocumentContext result = invocation.getArgument(5);
            result.put("$", "title", "first");
            return null;
        }).when(execution).executeRequest(eq("https://example.test/one"), any(), anyList(),
                any(), any(), any(), any(), anyList(), anyMap(), anyMap());
        doThrow(new ChallengeRequiredException("example.test", "https://example.test/two"))
                .when(execution).executeRequest(eq("https://example.test/two"), any(), anyList(),
                        any(), any(), any(), any(), anyList(), anyMap(), anyMap());

        var results = service.executeBatch("detail", List.of(
                new SpiderReqTO("detail", "https://example.test/one", null),
                new SpiderReqTO("detail", "https://example.test/two", null),
                new SpiderReqTO("detail", "https://example.test/three", null)));

        assertEquals(List.of("{\"title\":\"first\"}"), results.results());
        assertNotNull(results.stopReason());
        verify(notifications).notify(argThat((NotificationCreateTO event) ->
                "CHALLENGE_REQUIRED:example.test".equals(event.dedupKey())));
        verify(execution, never()).executeRequest(eq("https://example.test/three"), any(), anyList(),
                any(), any(), any(), any(), anyList(), anyMap(), anyMap());
    }

    @Test
    void notificationFailureStillReturnsCompletedResults() throws Exception {
        doThrow(new ChallengeRequiredException("example.test", "https://example.test/one"))
                .when(execution).executeRequest(eq("https://example.test/one"), any(), anyList(),
                        any(), any(), any(), any(), anyList(), anyMap(), anyMap());
        when(notifications.notify(any())).thenThrow(new IllegalStateException("db down"));

        var results = service.executeBatch("detail",
                List.of(new SpiderReqTO("detail", "https://example.test/one", null)));

        assertEquals(List.of(), results.results());
    }

    @Test
    void batchWithoutChallengesDoesNotNotify() throws Exception {
        service.executeBatch("detail", List.of(new SpiderReqTO("detail", "https://example.test/one", null)));

        verifyNoInteractions(notifications);
    }

    @Test
    void rejectsPrimeKeysForUrlOnlySpider() {
        when(configs.getById("detail")).thenReturn(new SpiderConfigTO("detail", "", 1, null, true, null, null));
        assertThrows(com.lsb.listProjectBackend.domain.common.LsbException.class,
                () -> service.executeBatch("detail", List.of(new SpiderReqTO("detail", null, List.of("one")))));
        verifyNoInteractions(items, cookies, headers, execution);
    }

    @Test
    void rejectsMixedBatchForUrlOnlySpiderBeforeExecutingAnyRequest() {
        when(configs.getById("detail")).thenReturn(new SpiderConfigTO("detail", "", 1, null, true, null, null));

        assertThrows(com.lsb.listProjectBackend.domain.common.LsbException.class,
                () -> service.executeBatch("detail", List.of(
                        new SpiderReqTO("detail", "https://example.test/one", null),
                        new SpiderReqTO("detail", "   ", List.of("two")))));

        verifyNoInteractions(items, cookies, headers, execution);
    }

    @Test
    void urlOnlySpiderAcceptsUrlsUsingBatchSpiderId() throws Exception {
        when(configs.getById("detail")).thenReturn(new SpiderConfigTO("detail", "", 1, null, true, null, null));

        var results = service.executeBatch("detail", List.of(
                new SpiderReqTO(null, "https://example.test/one", null),
                new SpiderReqTO("other", "https://example.test/two", null)));

        assertEquals(List.of("{}", "{}"), results.results());
        verify(configs).getById("detail");
        verify(items).getBySpiderId("detail");
        verify(execution).executeRequest(eq("https://example.test/one"), any(), anyList(), isNull(),
                isNull(), any(), isNull(), anyList(), anyMap(), anyMap());
        verify(execution).executeRequest(eq("https://example.test/two"), any(), anyList(), isNull(),
                isNull(), any(), isNull(), anyList(), anyMap(), anyMap());
    }

    @Test
    void emptyBatchDoesNotLoadSettings() throws Exception {
        assertEquals(List.of(), service.executeBatch("detail", List.of()).results());
        verifyNoInteractions(configs, items, cookies, headers, execution);
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 410})
    void missingPageIsMarkedAndDoesNotStopTheBatch(int status) throws Exception {
        failFirstRequest(new HttpStatusException("HTTP error", status, "https://example.test/one"));

        var results = executeOneAndTwo();

        assertEquals(List.of("{}", "{}"), results.results());
        assertEquals(Set.of(0), results.noDataIndexes());
        assertNull(results.stopReason());
    }

    @Test
    void otherHttpErrorStopsTheBatch() throws Exception {
        failFirstRequest(new HttpStatusException("HTTP error", 500, "https://example.test/one"));

        var results = executeOneAndTwo();

        assertEquals(List.of(), results.results());
        assertEquals(Set.of(), results.noDataIndexes());
        assertNotNull(results.stopReason());
        verify(execution, never()).executeRequest(eq("https://example.test/two"), any(), anyList(),
                any(), any(), any(), any(), anyList(), anyMap(), anyMap());
        verifyNoInteractions(notifications);
    }

    private void failFirstRequest(Exception failure) throws Exception {
        doThrow(failure).when(execution).executeRequest(eq("https://example.test/one"), any(), anyList(),
                any(), any(), any(), any(), anyList(), anyMap(), anyMap());
    }

    private SpiderBatchResultTO executeOneAndTwo() throws Exception {
        return service.executeBatch("detail", List.of(new SpiderReqTO("detail", "https://example.test/one", null),
                new SpiderReqTO("detail", "https://example.test/two", null)));
    }
}
