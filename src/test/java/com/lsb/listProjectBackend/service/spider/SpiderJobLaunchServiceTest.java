package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.dataset.DatasetTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.domain.spider.SpiderJobRequest;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;
import com.lsb.listProjectBackend.service.dataset.DatasetService;
import com.lsb.listProjectBackend.service.dataset.GroupDatasetService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpiderJobLaunchServiceTest {
    private final SpiderJobService spiderJobService = mock(SpiderJobService.class);
    private final SpiderService spiderService = mock(SpiderService.class);
    private final SpiderPaginationService spiderPaginationService = mock(SpiderPaginationService.class);
    private final DatasetService datasetService = mock(DatasetService.class);
    private final GroupDatasetService groupDatasetService = mock(GroupDatasetService.class);
    private final SpiderJobLaunchServiceImpl service = new SpiderJobLaunchServiceImpl(spiderJobService,
            spiderService, spiderPaginationService, datasetService, groupDatasetService);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() {
        when(spiderJobService.submit(anyList())).thenAnswer(call -> ((List<SpiderJobRequest>) call.getArgument(0))
                .stream()
                .map(request -> new SpiderJobTO("job", request.jobType(), request.description(), request.lockKeys(),
                        null, request.params(), Global.SpiderJobStatus.QUEUED, null, null, null, null))
                .toList());
    }

    @Test
    void paginationLocksWholePaginationRegardlessOfGroupId() throws Exception {
        when(spiderPaginationService.getById("p1")).thenReturn(mock(SpiderPaginationTO.class));
        when(spiderService.executePagination("p1", true, "g1")).thenReturn(List.of());

        SpiderJobRequest request = submittedRequest(() -> service.launchPagination("p1", true, "g1"));

        assertEquals(Global.SpiderJobType.PAGINATION, request.jobType());
        assertEquals(List.of("PAGINATION:p1"), request.lockKeys());
        assertEquals(Map.of("spiderPaginationId", "p1", "force", true, "groupId", "g1"), request.params());
        assertEquals("共 0 筆資料", request.task().run());
        verify(spiderService).executePagination("p1", true, "g1");
    }

    @Test
    void paginationWithBlankGroupIdRunsAllGroups() throws Exception {
        when(spiderPaginationService.getById("p1")).thenReturn(mock(SpiderPaginationTO.class));

        SpiderJobRequest request = submittedRequest(() -> service.launchPagination("p1", false, " "));
        request.task().run();

        assertEquals(List.of("PAGINATION:p1"), request.lockKeys());
        verify(spiderService).executePagination("p1", false, null);
    }

    @Test
    void missingPaginationIsNotSubmitted() {
        var error = assertThrows(LsbException.class, () -> service.launchPagination("missing", false, null));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
        verify(spiderJobService, never()).submit(anyList());
    }

    @Test
    void datasetListCreatesOneJobPerDistinctDataset() throws Exception {
        List<SpiderJobTO> jobs = service.launchDatasetListRefresh(List.of("a", "b", "a"), false);

        assertEquals(2, jobs.size());
        assertEquals(List.of("DATASET:a"), jobs.get(0).lockKeys());
        assertEquals(List.of("DATASET:b"), jobs.get(1).lockKeys());
    }

    @Test
    void paginationDatasetAlsoLocksItsPagination() throws Exception {
        var paginationConfig = new DatasetConfig();
        paginationConfig.setType(Global.DatasetConfigType.pagination);
        paginationConfig.setSpiderPaginationId("p1");
        var blankPaginationConfig = new DatasetConfig();
        blankPaginationConfig.setType(Global.DatasetConfigType.pagination);
        var textConfig = new DatasetConfig();
        textConfig.setType(Global.DatasetConfigType.text);
        textConfig.setSpiderPaginationId("p2");
        when(datasetService.getDatasetListByNameList(List.of("a", "b", "c"))).thenReturn(List.of(
                new DatasetTO("a", paginationConfig, null, null), new DatasetTO("b", blankPaginationConfig, null, null),
                new DatasetTO("c", textConfig, null, null)));

        List<SpiderJobTO> jobs = service.launchDatasetListRefresh(List.of("a", "b", "c"), false);

        assertEquals(List.of("DATASET:a", "PAGINATION:p1"), jobs.get(0).lockKeys());
        assertEquals(List.of("DATASET:b"), jobs.get(1).lockKeys());
        assertEquals(List.of("DATASET:c"), jobs.get(2).lockKeys());
    }

    @Test
    void singleDatasetRefreshUsesSameLocks() throws Exception {
        var paginationConfig = new DatasetConfig();
        paginationConfig.setType(Global.DatasetConfigType.pagination);
        paginationConfig.setSpiderPaginationId("p1");
        when(datasetService.existDataset("a")).thenReturn(true);
        when(datasetService.getDatasetListByNameList(List.of("a")))
                .thenReturn(List.of(new DatasetTO("a", paginationConfig, null, null)));

        assertEquals(List.of("DATASET:a", "PAGINATION:p1"), service.launchDatasetRefresh("a", false).lockKeys());
    }

    @Test
    void groupRefreshLocksGroupAndAllBoundDatasets() throws Exception {
        when(groupDatasetService.existGroupDataset("g")).thenReturn(true);
        when(datasetService.getDatasetNameListByGroup("g")).thenReturn(List.of("a", "b"));
        when(datasetService.refreshDataByGroup("g")).thenReturn(List.of("a"));

        SpiderJobRequest datasetGroup = submittedRequest(() -> service.launchDatasetGroupRefresh("g", false));
        assertEquals(List.of("GROUP:g", "DATASET:a", "DATASET:b"), datasetGroup.lockKeys());
        assertEquals("已刷新 1 個資料集：a", datasetGroup.task().run());
    }

    @Test
    void groupDatasetRefreshUsesSameLocks() throws Exception {
        when(groupDatasetService.existGroupDataset("g")).thenReturn(true);
        when(datasetService.getDatasetNameListByGroup("g")).thenReturn(List.of("a"));
        when(groupDatasetService.refreshApiGroupDataset("g")).thenReturn("摘要");

        SpiderJobRequest request = submittedRequest(() -> service.launchGroupDatasetRefresh("g", false));

        assertEquals("摘要", request.task().run());
        assertEquals(Global.SpiderJobType.GROUP_DATASET, request.jobType());
        assertEquals(List.of("GROUP:g", "DATASET:a"), request.lockKeys());
    }

    @Test
    void missingGroupIsNotSubmitted() {
        var error = assertThrows(LsbException.class, () -> service.launchGroupDatasetRefresh("missing", false));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatus());
        verify(spiderJobService, never()).submit(anyList());
    }

    @Test
    void forceDatasetRefreshIsPassedToServiceAndParams() throws Exception {
        when(datasetService.refreshData("a", true)).thenReturn("摘要");

        SpiderJobRequest request = submittedRequest(() -> service.launchDatasetListRefresh(List.of("a"), true));

        assertEquals("強制刷新資料集 a", request.description());
        assertEquals(Map.of("datasetName", "a", "force", true), request.params());
        assertEquals("摘要", request.task().run());
    }

    @Test
    void forceGroupRefreshKeepsGroupLocks() throws Exception {
        when(groupDatasetService.existGroupDataset("g")).thenReturn(true);
        when(datasetService.getDatasetNameListByGroup("g")).thenReturn(List.of("a", "b"));
        when(datasetService.forceRefreshDataByGroup("g")).thenReturn("摘要");

        SpiderJobRequest request = submittedRequest(() -> service.launchDatasetGroupRefresh("g", true));

        assertEquals(List.of("GROUP:g", "DATASET:a", "DATASET:b"), request.lockKeys());
        assertEquals("摘要", request.task().run());
        verify(datasetService, never()).refreshDataByGroup("g");
    }

    @Test
    void forceGroupDatasetRefreshUsesForceService() throws Exception {
        when(groupDatasetService.existGroupDataset("g")).thenReturn(true);
        when(groupDatasetService.syncApiGroupDataset("g")).thenReturn("摘要");

        SpiderJobRequest request = submittedRequest(() -> service.launchGroupDatasetRefresh("g", true));

        assertEquals("摘要", request.task().run());
        verify(groupDatasetService, never()).refreshApiGroupDataset("g");
    }

    @SuppressWarnings("unchecked")
    private SpiderJobRequest submittedRequest(Runnable launch) {
        launch.run();
        ArgumentCaptor<List<SpiderJobRequest>> requests = ArgumentCaptor.forClass(List.class);
        verify(spiderJobService).submit(requests.capture());
        assertEquals(1, requests.getValue().size());
        return requests.getValue().getFirst();
    }
}
