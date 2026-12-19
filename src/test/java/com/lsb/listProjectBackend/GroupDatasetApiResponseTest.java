package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.connection.ApiRequestConfigTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.*;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetDataRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetRepository;
import com.lsb.listProjectBackend.service.connection.ApiRequestConfigService;
import com.lsb.listProjectBackend.service.dataset.GroupDatasetServiceImpl;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupDatasetApiResponseTest {
    private final GroupDatasetRepository groups = mock(GroupDatasetRepository.class);
    private final GroupDatasetDataRepository rows = mock(GroupDatasetDataRepository.class);
    private final ApiRequestConfigService apis = mock(ApiRequestConfigService.class);
    private final GroupDatasetServiceImpl service = new GroupDatasetServiceImpl(groups, apis, rows, null);
    private final ApiRequestConfigTO api = new ApiRequestConfigTO("api", "", null, null, null);
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setup() {
        var reference = new GroupDatasetApi();
        reference.setApiId("api");
        var config = new GroupDatasetConfig();
        config.setType(Global.GroupDatasetConfigType.api);
        config.setByKey("id");
        config.setGroupDatasetApiList(List.of(reference));
        var group = new GroupDataset();
        group.setConfig(config);
        when(groups.findById("group")).thenReturn(Optional.of(group));
        when(apis.getListById(List.of("api"))).thenReturn(List.of(api));
    }

    @Test
    void storesObjectsAndObjectArraysAsRows() throws Exception {
        for (String response : List.of("{\"id\":\"one\",\"value\":true}",
                "[{\"id\":\"one\",\"value\":true}]")) {
            clearInvocations(rows);
            when(apis.callApiWithParams(api, json.createObjectNode())).thenReturn(json.readTree(response));
            service.refreshApiGroupDataset("group");
            var captor = org.mockito.ArgumentCaptor.forClass(Iterable.class);
            verify(rows).saveAll(captor.capture());
            var stored = (GroupDatasetData) captor.getValue().iterator().next();
            assertEquals("group", stored.getGroupName());
            assertEquals("one", stored.getPrimeValue());
            assertEquals(true, stored.getJson().get("value"));
        }
    }

    @Test
    void spiderGroupIsNotRefreshedAndExplainsWhere() throws Exception {
        var config = new GroupDatasetConfig();
        config.setType(Global.GroupDatasetConfigType.spider);
        var group = new GroupDataset();
        group.setConfig(config);
        when(groups.findById("spider-group")).thenReturn(Optional.of(group));

        assertEquals("不是 API 群組，資料由 dataset 刷新時補齊", service.refreshApiGroupDataset("spider-group"));
        assertEquals("不是 API 群組，資料由 dataset 刷新時補齊", service.syncApiGroupDataset("spider-group"));
        verifyNoInteractions(apis, rows);
    }

    @Test
    void savesOnceAfterAllApiCallsAndKeepsSuccessfulResultsWhenOneFails() throws Exception {
        var failedApi = new ApiRequestConfigTO("failed", "", null, null, null);
        var lastApi = new ApiRequestConfigTO("last", "", null, null, null);
        when(apis.getListById(List.of("api"))).thenReturn(List.of(api, failedApi, lastApi));
        when(apis.callApiWithParams(api, json.createObjectNode())).thenReturn(json.readTree("[{\"id\":\"one\"},{\"id\":\"two\"}]"));
        when(apis.callApiWithParams(failedApi, json.createObjectNode())).thenThrow(new IllegalStateException("API unavailable"));
        when(apis.callApiWithParams(lastApi, json.createObjectNode())).thenReturn(json.readTree("{\"id\":\"three\"}"));

        service.refreshApiGroupDataset("group");

        var captor = org.mockito.ArgumentCaptor.forClass(Iterable.class);
        var order = inOrder(apis, rows);
        order.verify(apis).getListById(List.of("api"));
        order.verify(apis).callApiWithParams(api, json.createObjectNode());
        order.verify(apis).callApiWithParams(failedApi, json.createObjectNode());
        order.verify(apis).callApiWithParams(lastApi, json.createObjectNode());
        order.verify(rows).saveAll(captor.capture());
        verifyNoMoreInteractions(rows);
        var savedIds = new java.util.ArrayList<String>();
        for (Object row : captor.getValue()) {
            savedIds.add(((GroupDatasetData) row).getPrimeValue());
        }
        assertEquals(List.of("one", "two", "three"), savedIds);
    }

    @Test
    void skipsDatabaseWriteWhenNoApiReturnsRows() throws Exception {
        when(apis.callApiWithParams(api, json.createObjectNode())).thenReturn(json.readTree("[]"));
        service.refreshApiGroupDataset("group");
        verifyNoInteractions(rows);
    }

    @Test
    void doesNotStoreScalarOrMixedArrayResponses() throws Exception {
        for (String response : List.of("true", "42", "\"text\"", "[{\"id\":\"one\"},false]")) {
            when(apis.callApiWithParams(api, json.createObjectNode())).thenReturn(json.readTree(response));
            service.refreshApiGroupDataset("group");
        }
        verifyNoInteractions(rows);
    }

    @Test
    void forceRefreshDeletesRowsMissingFromApi() throws Exception {
        when(apis.callApiWithParams(api, json.createObjectNode())).thenReturn(json.readTree("[{\"id\":\"one\"},{\"id\":\"two\"}]"));
        when(rows.findPrimeValuesByGroupName("group")).thenReturn(List.of("one", "gone"));

        assertEquals("已刷新群組資料，更新 2 筆、刪除 1 筆", service.syncApiGroupDataset("group"));

        verify(rows).saveAll(any());
        verify(rows).deleteByGroupNameAndPrimeValues("group", List.of("gone"));
    }

    @Test
    void forceRefreshChangesNothingWhenAnyApiFailsOrReturnsNoRows() throws Exception {
        var secondApi = new ApiRequestConfigTO("second", "", null, null, null);
        when(apis.getListById(List.of("api"))).thenReturn(List.of(api, secondApi));
        when(apis.callApiWithParams(api, json.createObjectNode())).thenReturn(json.readTree("{\"id\":\"one\"}"));
        when(apis.callApiWithParams(secondApi, json.createObjectNode())).thenThrow(new IllegalStateException("API unavailable"))
                .thenReturn(json.readTree("[]"));

        assertForceRefreshRejected();
        assertForceRefreshRejected();
    }

    @Test
    void forceRefreshChangesNothingWhenApiConfigIsMissing() {
        when(apis.getListById(List.of("api"))).thenReturn(List.of());

        assertForceRefreshRejected();
    }

    private void assertForceRefreshRejected() {
        var error = assertThrows(LsbException.class, () -> service.syncApiGroupDataset("group"));
        assertEquals(ErrorCode.GROUP_DATASET_API_INCOMPLETE, error.getErrorCode());
        verifyNoInteractions(rows);
    }
}
