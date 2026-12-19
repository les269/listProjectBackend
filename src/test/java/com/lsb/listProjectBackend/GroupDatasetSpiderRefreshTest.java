package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.dataset.DatasetQuickRefreshTO;
import com.lsb.listProjectBackend.domain.spider.SpiderBatchResultTO;
import com.lsb.listProjectBackend.domain.spider.SpiderReqTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.*;
import com.lsb.listProjectBackend.mapper.dataset.GroupDatasetDataMapper;
import com.lsb.listProjectBackend.repository.dynamic.dataset.*;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationData;
import com.lsb.listProjectBackend.repository.dynamic.spider.SpiderPaginationDataRepository;
import com.lsb.listProjectBackend.service.dataset.*;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import com.lsb.listProjectBackend.service.spider.SpiderService;
import com.lsb.listProjectBackend.service.file.ImageService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GroupDatasetSpiderRefreshTest {
    @TempDir
    java.nio.file.Path directory;
    private final DatasetRepository datasets = mock(DatasetRepository.class);
    private final GroupDatasetRepository groups = mock(GroupDatasetRepository.class);
    private final GroupDatasetDataRepository rows = mock(GroupDatasetDataRepository.class);
    private final DatasetDataRepository datasetRows = mock(DatasetDataRepository.class);
    private final GroupDatasetService groupService = mock(GroupDatasetService.class);
    private final SpiderService spiders = mock(SpiderService.class);
    private final GroupDatasetDataMapper copies = mock(GroupDatasetDataMapper.class);
    private final ImageService images = mock(ImageService.class);
    private final SpiderPaginationDataRepository paginationRows = mock(SpiderPaginationDataRepository.class);
    private final SpiderJobService spiderJobService = mock(SpiderJobService.class);
    private final DatasetServiceImpl service = new DatasetServiceImpl(datasets, rows, groups, groupService,
            spiders, spiderJobService, new DatasetSourceReader(paginationRows), new DatasetFilingService(),
            new DatasetSpiderCrawler(spiders, rows, copies), new DatasetRowBuilder(), datasetRows, images, null,
            null);
    private final GroupDatasetConfig config = new GroupDatasetConfig();

    @BeforeEach
    void setup() throws Exception {
        // 預設每一筆都成功但沒有擷取到欄位
        when(spiders.executeBatch(any(), anyList())).thenAnswer(invocation -> completed(
                Collections.nCopies(invocation.<List<SpiderReqTO>>getArgument(1).size(), "{}").toArray(String[]::new)));
        var spider = new GroupDatasetSpider();
        spider.setSpiderId("detail");
        spider.setDefault(true);
        config.setType(Global.GroupDatasetConfigType.spider);
        config.setByKey("id");
        config.setGroupDatasetSpiderList(List.of(spider));
        config.setGroupDatasetFieldList(List.of());
        var group = new GroupDataset();
        group.setConfig(config);
        when(groups.findById("group")).thenReturn(Optional.of(group));
        var datasetConfig = new DatasetConfig();
        datasetConfig.setType(Global.DatasetConfigType.text);
        datasetConfig.setGroupName("group");
        datasetConfig.setSpiderText("one\ntwo");
        datasetConfig.setFieldList(List.of());
        var dataset = new Dataset();
        dataset.setName("dataset");
        dataset.setConfig(datasetConfig);
        when(datasets.findById("dataset")).thenReturn(Optional.of(dataset));
        when(rows.findByGroupName("group")).thenReturn(List.of());
        when(copies.toCopyEntityList(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void downloadsImagesUsingGroupSettingsSharedByDatasets() throws Exception {
        config.setAutoImageDownload(true);
        config.setImageByKey("cover");
        config.setImageSaveFolder(directory.toString());
        var row = new GroupDatasetData();
        row.setPrimeValue("one");
        row.setJson(new HashMap<>(Map.of("id", "one", "cover", "https://example.test/cover.jpg",
                "__image_referer", "https://example.test/detail")));
        when(rows.findByGroupName("group")).thenReturn(List.of(row));
        var first = datasets.findById("dataset").orElseThrow();
        first.getConfig().setType(Global.DatasetConfigType.all);
        var second = new Dataset();
        second.setName("second");
        var secondConfig = new DatasetConfig();
        secondConfig.setGroupName("group");
        secondConfig.setType(Global.DatasetConfigType.all);
        second.setConfig(secondConfig);
        when(datasets.findById("second")).thenReturn(Optional.of(second));

        service.refreshData("dataset", false);
        service.refreshData("second", false);

        verify(images, times(2)).downloadImageFromUrl("https://example.test/cover.jpg", directory.toString(),
                "one", Map.of(), null, "https://example.test/detail");
    }

    @Test
    void disabledGroupDoesNotDownloadImages() throws Exception {
        config.setAutoImageDownload(false);
        var dataset = datasets.findById("dataset").orElseThrow();
        dataset.getConfig().setType(Global.DatasetConfigType.all);

        service.refreshData("dataset", false);

        verifyNoInteractions(images);
        verify(rows).findByGroupName("group");
    }

    @Test
    void skipsExistingImagesAndRowsWithoutGroupImageField() throws Exception {
        config.setAutoImageDownload(true);
        config.setImageByKey("cover");
        config.setImageSaveFolder(directory.toString());
        java.nio.file.Files.writeString(directory.resolve("one"), "existing");
        var existing = new GroupDatasetData();
        existing.setPrimeValue("one");
        existing.setJson(new HashMap<>(Map.of("cover", "https://example.test/one.jpg")));
        var missing = new GroupDatasetData();
        missing.setPrimeValue("two");
        missing.setJson(new HashMap<>());
        when(rows.findByGroupName("group")).thenReturn(List.of(existing, missing));
        var dataset = datasets.findById("dataset").orElseThrow();
        dataset.getConfig().setType(Global.DatasetConfigType.all);

        service.refreshData("dataset", false);

        verifyNoInteractions(images);
    }

    @Test
    void executesDefaultSpiderBatchThenSavesAllNewRowsOnce() throws Exception {
        var requests = List.of(new SpiderReqTO("detail", null, List.of("one")),
                new SpiderReqTO("detail", null, List.of("two")));
        when(spiders.executeBatch("detail", requests)).thenReturn(completed("{\"title\":\"First\"}",
                "{\"title\":\"Second\"}"));

        service.refreshData("dataset", false);

        var saved = ArgumentCaptor.forClass(Iterable.class);
        var order = inOrder(spiders, rows, datasetRows);
        order.verify(rows).findByGroupName("group");
        order.verify(spiders).executeBatch("detail", requests);
        order.verify(rows).saveAll(saved.capture());
        order.verify(datasetRows).save(any(DatasetData.class));
        var values = new ArrayList<GroupDatasetData>();
        saved.getValue().forEach(value -> values.add((GroupDatasetData) value));
        assertEquals(List.of("one", "two"), values.stream().map(GroupDatasetData::getPrimeValue).toList());
        assertEquals("one", values.getFirst().getJson().get("id"));
        assertEquals("First", values.getFirst().getJson().get("title"));
    }

    @Test
    void stoppedBatchSavesCompletedRowsButKeepsDatasetData() throws Exception {
        var requests = List.of(new SpiderReqTO("detail", null, List.of("one")),
                new SpiderReqTO("detail", null, List.of("two")));
        when(spiders.executeBatch("detail", requests)).thenReturn(
                new SpiderBatchResultTO(List.of("{\"title\":\"First\"}"), Set.of(), "timeout"));

        var error = assertThrows(LsbException.class, () -> service.refreshData("dataset", false));

        assertEquals(ErrorCode.DATASET_REFRESH_STOPPED, error.getErrorCode());
        assertEquals(Map.of("success", 1, "noData", 0, "failed", 1, "skipped", 0, "reason", "timeout"),
                error.getArgs());

        var saved = ArgumentCaptor.forClass(Iterable.class);
        verify(rows).saveAll(saved.capture());
        var values = new ArrayList<GroupDatasetData>();
        saved.getValue().forEach(value -> values.add((GroupDatasetData) value));
        assertEquals(List.of("one"), values.stream().map(GroupDatasetData::getPrimeValue).toList());
        verify(datasetRows, never()).save(any());
    }

    @Test
    void emptySpiderResultStillSavesPrimaryKeyAndOtherRows() throws Exception {
        var requests = List.of(new SpiderReqTO("detail", null, List.of("one")),
                new SpiderReqTO("detail", null, List.of("two")));
        when(spiders.executeBatch("detail", requests)).thenReturn(completed("{}", "{\"title\":\"Second\"}"));

        service.refreshData("dataset", false);

        var saved = ArgumentCaptor.forClass(Iterable.class);
        verify(rows).saveAll(saved.capture());
        var values = new ArrayList<GroupDatasetData>();
        saved.getValue().forEach(value -> values.add((GroupDatasetData) value));
        assertEquals(List.of("one", "two"), values.stream().map(GroupDatasetData::getPrimeValue).toList());
        assertEquals(Map.of("id", "one"), values.getFirst().getJson());
        assertEquals("Second", values.getLast().getJson().get("title"));
    }

    @Test
    void paginationUsesSpiderPaginationDataIdAndUrlKey() throws Exception {
        var datasetConfig = datasets.findById("dataset").orElseThrow().getConfig();
        datasetConfig.setType(Global.DatasetConfigType.pagination);
        datasetConfig.setSpiderPaginationId("list");
        datasetConfig.setUrlKey("$.link");
        var existing = row("old", Map.of("id", "old", "title", "Old"));
        when(rows.findByGroupName("group")).thenReturn(List.of(existing));
        when(paginationRows.findAllBySpiderPaginationId("list")).thenReturn(List.of(
                paginationRow("2024", "old", Map.of("link", "https://example.test/old")),
                paginationRow("2024", "new", Map.of("link", List.of("https://example.test/new"))),
                paginationRow("2025", "new", Map.of("link", "https://example.test/duplicate")),
                paginationRow("2025", "nolink", Map.of())));
        var requests = List.of(
                new SpiderReqTO("detail", "https://example.test/new", List.of("new", "https://example.test/new")),
                new SpiderReqTO("detail", null, List.of("nolink")));
        when(spiders.executeBatch("detail", requests)).thenReturn(completed("{\"title\":\"New\"}", "{}"));

        service.refreshData("dataset", false);

        verify(paginationRows, times(1)).findAllBySpiderPaginationId("list");
        var saved = ArgumentCaptor.forClass(Iterable.class);
        verify(rows).saveAll(saved.capture());
        var values = new ArrayList<GroupDatasetData>();
        saved.getValue().forEach(value -> values.add((GroupDatasetData) value));
        assertEquals(List.of("new", "nolink"), values.stream().map(GroupDatasetData::getPrimeValue).toList());
        assertEquals("New", values.getFirst().getJson().get("title"));
        assertEquals(List.of("old", "new", "nolink"),
                savedData().stream().map(item -> item.get("id")).toList());
    }

    @Test
    void paginationRunsPaginationSpiderBeforeReading() throws Exception {
        var datasetConfig = paginationConfig(List.of("2026"));

        service.refreshData("dataset", false);

        var order = inOrder(spiders, paginationRows);
        order.verify(spiders).executePaginationGroups("list", false, datasetConfig.getSpiderPaginationGroupIds());
        order.verify(paginationRows).findAllBySpiderPaginationIdAndGroupIdIn("list", List.of("2026"));
        verify(paginationRows, never()).findAllBySpiderPaginationId(any());
    }

    @Test
    void paginationSpiderFailureFailsRefreshWithoutDetailSpider() throws Exception {
        paginationConfig(null);
        when(spiders.executePaginationGroups("list", false, null)).thenThrow(new IllegalStateException("boom"));

        assertThrows(IllegalStateException.class, () -> service.refreshData("dataset", false));

        verifyNoInteractions(paginationRows);
        verify(spiders, never()).executeBatch(any(), any());
        verify(datasetRows, never()).save(any());
    }

    @Test
    void nonPaginationRefreshDoesNotRunPaginationSpider() throws Exception {
        when(spiders.executeBatch(eq("detail"), anyList())).thenReturn(completed("{}", "{}"));

        service.refreshData("dataset", false);

        verify(spiders, never()).executePaginationGroups(any(), anyBoolean(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"new,ranking", "ranking,new"})
    void overlappingDataIdUsesFirstGroupInList(String order) throws Exception {
        List<String> groupIds = List.of(order.split(","));
        paginationConfig(groupIds);
        when(paginationRows.findAllBySpiderPaginationIdAndGroupIdIn("list", groupIds)).thenReturn(List.of(
                paginationRow("ranking", "A", Map.of("link", "https://example.test/ranking")),
                paginationRow("new", "A", Map.of("link", "https://example.test/new"))));

        service.refreshData("dataset", false);

        String expectedUrl = "https://example.test/" + groupIds.getFirst();
        verify(spiders).executeBatch("detail",
                List.of(new SpiderReqTO("detail", expectedUrl, List.of("A", expectedUrl))));
    }

    @Test
    void allGroupsOverlapUsesGroupIdStringOrder() throws Exception {
        paginationConfig(null);
        when(paginationRows.findAllBySpiderPaginationId("list")).thenReturn(List.of(
                paginationRow("2026", "A", Map.of("link", "https://example.test/2026")),
                paginationRow("2025", "A", Map.of("link", "https://example.test/2025"))));

        service.refreshData("dataset", false);

        verify(spiders).executeBatch("detail",
                List.of(new SpiderReqTO("detail", "https://example.test/2025", List.of("A", "https://example.test/2025"))));
    }

    @Test
    void duplicatedGroupIdsAreQueriedOnce() throws Exception {
        paginationConfig(List.of("2026", "2026"));

        service.refreshData("dataset", false);

        verify(paginationRows).findAllBySpiderPaginationIdAndGroupIdIn("list", List.of("2026"));
    }

    @Test
    void pagingGroupFilterRemovesKeysOfOtherGroups() throws Exception {
        paginationConfig(List.of("2026"));
        when(rows.findByGroupName("group")).thenReturn(List.of(row("old", Map.of("id", "old")),
                row("kept", Map.of("id", "kept"))));
        when(paginationRows.findAllBySpiderPaginationIdAndGroupIdIn("list", List.of("2026")))
                .thenReturn(List.of(paginationRow("2026", "kept", Map.of())));

        service.refreshData("dataset", false);

        assertEquals(List.of("kept"), savedData().stream().map(item -> item.get("id")).toList());
        verify(spiders, never()).executeBatch(any(), any());
    }

    @Test
    void quickRefreshDoesNotRunPaginationAndRejectsKeyOutsideSelectedGroups() throws Exception {
        paginationConfig(List.of("2026"));
        storedData(List.of(Map.of("id", "one", "title", "First")));
        when(paginationRows.findAllBySpiderPaginationIdAndGroupIdIn("list", List.of("2026")))
                .thenReturn(List.of(paginationRow("2026", "other", Map.of())));
        when(spiders.executeByPrimeKeyList("detail", List.of("one"))).thenReturn("{\"title\":\"New\"}");

        var result = service.quickRefresh(params("one"));

        assertEquals(Map.of(), result);
        assertEquals(List.of(), savedData());
        verify(spiders, never()).executePaginationGroups(any(), anyBoolean(), any());
    }

    @Test
    void paginationWithoutSpiderPaginationIdHasNoSource() throws Exception {
        var datasetConfig = datasets.findById("dataset").orElseThrow().getConfig();
        datasetConfig.setType(Global.DatasetConfigType.pagination);

        service.refreshData("dataset", false);

        verifyNoInteractions(paginationRows, spiders);
        assertTrue(savedData().isEmpty());
    }

    @Test
    void missingDefaultSpiderDoesNotExecuteOrSaveNewGroupRows() throws Exception {
        config.setGroupDatasetSpiderList(null);
        service.refreshData("dataset", false);
        verifyNoInteractions(spiders);
        verify(rows, never()).saveAll(any());
        verify(datasetRows).save(any(DatasetData.class));
    }

    @Test
    void quickRefreshReadsSpiderId() {
        var json = new tools.jackson.databind.ObjectMapper();
        var newRequest = json.readValue("""
                {"datasetName":"dataset","spiderId":"detail","quickRefreshType":"url","url":"https://example.test"}
                """, DatasetQuickRefreshTO.class);
        assertEquals("detail", newRequest.spiderId());
    }

    @Test
    void quickRefreshUsesSpider() throws Exception {
        when(spiders.executeByUrl("detail", "https://example.test/one"))
                .thenReturn("{\"id\":\"one\",\"title\":\"Updated\"}");

        var result = service.quickRefresh(new DatasetQuickRefreshTO("id", "one", "detail", "dataset",
                "https://example.test/one", Global.QuickRefreshType.url, List.of()));

        assertEquals("Updated", result.get("title"));
        verify(spiders).executeByUrl("detail", "https://example.test/one");
        verify(rows).save(any(GroupDatasetData.class));
    }

    @Test
    void quickRefreshIsRejectedWhileDatasetOrGroupIsLocked() throws Exception {
        doThrow(new LsbException("已有進行中的爬蟲任務", HttpStatus.CONFLICT)).when(spiderJobService)
                .checkNotLocked(List.of("DATASET:dataset", "GROUP:group"));

        var error = assertThrows(LsbException.class, () -> service.quickRefresh(params("one")));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(spiders, never()).executeByPrimeKeyList(any(), any());
        verify(rows, never()).save(any(GroupDatasetData.class));
    }

    @Test
    void quickRefreshReplacesOnlyMatchingRowWithoutFullRefresh() throws Exception {
        storedData(List.of(Map.of("id", "one", "title", "Old"), Map.of("id", "two", "title", "Second")));
        var custom = new DatasetField();
        custom.setType(Global.DatasetFieldType.fixedString);
        custom.setKey("label");
        custom.setFixedString("[${title}]");
        datasets.findById("dataset").orElseThrow().getConfig().setFieldList(List.of(custom));
        when(spiders.executeByPrimeKeyList("detail", List.of("one"))).thenReturn("{\"title\":\"New\"}");

        var result = service.quickRefresh(params("one"));

        assertEquals(List.of(Map.of("id", "one", "title", "New", "label", "[New]"),
                Map.of("id", "two", "title", "Second")), savedData());
        assertEquals("[New]", result.get("label"));
        verify(groupService, never()).refreshApiGroupDataset(any());
        verify(rows, never()).findByGroupName(any());
        verify(spiders, never()).executeBatch(any(), any());
    }

    @Test
    void quickRefreshAppendsRowMissingFromDatasetData() throws Exception {
        storedData(List.of(Map.of("id", "one", "title", "First")));
        when(spiders.executeByPrimeKeyList("detail", List.of("two"))).thenReturn("{\"title\":\"Second\"}");

        service.quickRefresh(params("two"));

        assertEquals(List.of(Map.of("id", "one", "title", "First"), Map.of("id", "two", "title", "Second")),
                savedData());
    }

    @Test
    void quickRefreshRemovesRowExcludedByFilter() throws Exception {
        storedData(List.of(Map.of("id", "one", "title", "First"), Map.of("id", "two", "title", "Second")));
        var filter = new com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition();
        filter.setConditionType(Global.ExtractionStepCondition.NOT_EQUALS);
        filter.setKey("$.title");
        filter.setValue("Hidden");
        datasets.findById("dataset").orElseThrow().getConfig().setExtractionConditions(List.of(filter));
        when(spiders.executeByPrimeKeyList("detail", List.of("one"))).thenReturn("{\"title\":\"Hidden\"}");

        var result = service.quickRefresh(params("one"));

        assertEquals(Map.of(), result);
        assertEquals(List.of(Map.of("id", "two", "title", "Second")), savedData());
        verify(rows).save(any(GroupDatasetData.class));
    }

    @Test
    void quickRefreshDoesNotAddKeyOutsideDatasetSource() throws Exception {
        storedData(List.of(Map.of("id", "one", "title", "First")));
        when(spiders.executeByPrimeKeyList("detail", List.of("other"))).thenReturn("{\"title\":\"Other\"}");

        var result = service.quickRefresh(params("other"));

        assertEquals(Map.of(), result);
        verify(datasetRows, never()).save(any());
    }

    @Test
    void quickRefreshFileTypeUsesOnlyMatchingFile() throws Exception {
        java.nio.file.Files.writeString(directory.resolve("one.zip"), "12345");
        java.nio.file.Files.createFile(directory.resolve("two.zip"));
        var datasetConfig = datasets.findById("dataset").orElseThrow().getConfig();
        datasetConfig.setType(Global.DatasetConfigType.file);
        datasetConfig.setFilePath(directory.toString());
        var size = new DatasetField();
        size.setType(Global.DatasetFieldType.fileSize);
        size.setKey("size");
        datasetConfig.setFieldList(List.of(size));
        when(spiders.executeByPrimeKeyList("detail", List.of("one"))).thenReturn("{\"title\":\"First\"}");

        service.quickRefresh(params("one"));

        assertEquals(List.of(Map.of("id", "one", "title", "First", "size", "5")), savedData());
    }

    @Test
    void quickRefreshDownloadsOnlyRefreshedRowImage() throws Exception {
        config.setAutoImageDownload(true);
        config.setImageByKey("cover");
        config.setImageSaveFolder(directory.toString());
        when(spiders.executeByPrimeKeyList("detail", List.of("one")))
                .thenReturn("{\"cover\":\"https://example.test/one.jpg\"}");

        service.quickRefresh(params("one"));

        verify(images).downloadImageFromUrl("https://example.test/one.jpg", directory.toString(), "one",
                Map.of(), null, null);
        verify(rows, never()).findByGroupName(any());
    }

    @Test
    void quickRefreshRequiresSpiderSelectionBeforeWritingRows() {
        assertThrows(IllegalArgumentException.class, () -> service.quickRefresh(new DatasetQuickRefreshTO(
                "id", "one", null, "dataset", null, Global.QuickRefreshType.params, List.of("one"))));
        verifyNoInteractions(spiders, rows);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"id\":\"wrong\",\"title\":\"Updated\"}"})
    void quickRefreshPreservesExistingFieldsAndSourcePrimaryKey(String response) throws Exception {
        var existing = row("one", Map.of("id", "one", "title", "Original", "image", "cover.jpg"));
        when(rows.findById(new GroupDatasetDataPK("group", "one"))).thenReturn(Optional.of(existing));
        when(spiders.executeByPrimeKeyList("detail", List.of("one"))).thenReturn(response);

        var result = service.quickRefresh(params("one"));

        assertEquals("one", result.get("id"));
        assertEquals("cover.jpg", result.get("image"));
        assertEquals(response.equals("{}") ? "Original" : "Updated", result.get("title"));
        verify(rows).save(existing);
    }

    @Test
    void quickRefreshRejectsWrongKeyBeforeCrawlingOrWriting() {
        assertThrows(IllegalArgumentException.class, () -> service.quickRefresh(new DatasetQuickRefreshTO(
                "wrongKey", "one", "detail", "dataset", null, Global.QuickRefreshType.params, List.of("one"))));
        verifyNoInteractions(spiders, rows);
    }

    @Test
    void quickRefreshRejectsNullResponseWithoutOverwritingExistingData() throws Exception {
        when(spiders.executeByPrimeKeyList("detail", List.of("one"))).thenReturn("null");
        assertThrows(IllegalArgumentException.class, () -> service.quickRefresh(new DatasetQuickRefreshTO(
                "id", "one", "detail", "dataset", null, Global.QuickRefreshType.params, List.of("one"))));
        verifyNoInteractions(rows);
    }

    @ParameterizedTest
    @ValueSource(strings = {"text", "file", "folder", "all"})
    void listRestoresStoredPrimaryKeyEvenWhenJsonOrCustomFieldHasWrongKey(String source) throws Exception {
        var datasetConfig = datasets.findById("dataset").orElseThrow().getConfig();
        datasetConfig.setType(Global.DatasetConfigType.valueOf(source));
        datasetConfig.setSpiderText("one");
        datasetConfig.setFilePath(directory.toString());
        datasetConfig.setFolderPath(directory.toString());
        if (source.equals("file")) {
            java.nio.file.Files.createFile(directory.resolve("one.zip"));
        } else if (source.equals("folder")) {
            java.nio.file.Files.createDirectory(directory.resolve("one"));
        }
        var custom = new DatasetField();
        custom.setType(Global.DatasetFieldType.fixedString);
        custom.setKey("id");
        custom.setFixedString("wrong");
        datasetConfig.setFieldList(List.of(custom));
        var existing = row("one", Map.of("title", "Original"));
        when(rows.findByGroupName("group")).thenReturn(List.of(existing));

        service.refreshData("dataset", false);

        var saved = ArgumentCaptor.forClass(DatasetData.class);
        verify(datasetRows).save(saved.capture());
        assertEquals(List.of(Map.of("id", "one", "title", "Original")), saved.getValue().getData());
        verifyNoInteractions(spiders);
    }

    private DatasetQuickRefreshTO params(String key) {
        return new DatasetQuickRefreshTO("id", key, "detail", "dataset", null, Global.QuickRefreshType.params,
                List.of(key));
    }

    private void storedData(List<Map<String, Object>> data) {
        var stored = new DatasetData();
        stored.setDatasetName("dataset");
        stored.setData(new ArrayList<>(data));
        when(datasetRows.findById("dataset")).thenReturn(Optional.of(stored));
    }

    private List<Map<String, Object>> savedData() {
        var saved = ArgumentCaptor.forClass(DatasetData.class);
        verify(datasetRows).save(saved.capture());
        return saved.getValue().getData();
    }

    private DatasetConfig paginationConfig(List<String> groupIds) {
        var datasetConfig = datasets.findById("dataset").orElseThrow().getConfig();
        datasetConfig.setType(Global.DatasetConfigType.pagination);
        datasetConfig.setSpiderPaginationId("list");
        datasetConfig.setUrlKey("$.link");
        datasetConfig.setSpiderPaginationGroupIds(groupIds);
        return datasetConfig;
    }

    private SpiderPaginationData paginationRow(String groupId, String dataId, Map<String, Object> data) {
        var row = new SpiderPaginationData();
        row.setSpiderPaginationId("list");
        row.setGroupId(groupId);
        row.setDataId(dataId);
        row.setData(new LinkedHashMap<>(data));
        return row;
    }

    private GroupDatasetData row(String key, Map<String, Object> json) {
        var row = new GroupDatasetData();
        row.setGroupName("group");
        row.setPrimeValue(key);
        row.setJson(new LinkedHashMap<>(json));
        return row;
    }

    @Test
    void forceRefreshRecrawlsExistingKeysAndMergesResults() throws Exception {
        when(rows.findByGroupName("group")).thenReturn(List.of(
                row("one", Map.of("id", "one", "title", "Old", "cover", "old.jpg", "note", "kept"))));
        var requests = List.of(new SpiderReqTO("detail", null, List.of("one")),
                new SpiderReqTO("detail", null, List.of("two")));
        when(spiders.executeBatch("detail", requests))
                .thenReturn(completed("{\"title\":\"New\",\"cover\":\"\"}", "{\"title\":\"Second\"}"));

        String message = service.refreshData("dataset", true);

        // 抓不到的欄位以空值覆蓋，爬蟲沒有回傳的欄位保留，且同主鍵不重複
        assertEquals(List.of(Map.of("id", "one", "title", "New", "cover", "", "note", "kept"),
                Map.of("id", "two", "title", "Second")), savedData());
        assertEquals("已刷新，爬取成功 2 筆、查無資料 0 筆", message);
    }

    @Test
    void mergeUsesRowsReadAfterCrawling() throws Exception {
        when(rows.findByGroupName("group")).thenReturn(
                List.of(row("one", Map.of("id", "one", "other", "before"))),
                List.of(row("one", Map.of("id", "one", "other", "after"))));

        service.refreshData("dataset", true);

        assertEquals("after", savedData().getFirst().get("other"));
    }

    @Test
    void noDataKeepsExistingRowButStoresNewKey() throws Exception {
        when(rows.findByGroupName("group")).thenReturn(List.of(row("one", Map.of("id", "one", "title", "Old"))));
        when(spiders.executeBatch(eq("detail"), anyList())).thenReturn(
                new SpiderBatchResultTO(List.of("{\"title\":\"\"}", "{}"), Set.of(0, 1), null));

        String message = service.refreshData("dataset", true);

        assertEquals(List.of("two"), savedGroupKeys());
        assertEquals(List.of(Map.of("id", "one", "title", "Old"), Map.of("id", "two")), savedData());
        assertEquals("已刷新，爬取成功 0 筆、查無資料 2 筆", message);
    }

    @Test
    void firstRequestFailureWritesNothing() throws Exception {
        when(spiders.executeBatch(eq("detail"), anyList()))
                .thenReturn(new SpiderBatchResultTO(List.of(), Set.of(), "timeout"));

        var error = assertThrows(LsbException.class, () -> service.refreshData("dataset", true));

        assertEquals(1, error.getArgs().get("failed"));
        assertEquals(1, error.getArgs().get("skipped"));
        verify(rows, never()).saveAll(any());
        verify(datasetRows, never()).save(any());
    }

    @Test
    void forceRefreshForcesPaginationSpider() throws Exception {
        paginationConfig(List.of("2026"));

        service.refreshData("dataset", true);

        verify(spiders).executePaginationGroups("list", true, List.of("2026"));
    }

    @Test
    void forceRefreshByGroupCrawlsDistinctKeysOnceAndRebuildsAllDatasets() throws Exception {
        groupDatasets();
        when(paginationRows.findAllBySpiderPaginationIdIn(List.of("list"))).thenReturn(List.of(
                paginationRow("2026", "two", Map.of("link", "https://example.test/two")),
                paginationRow("2026", "three", Map.of("link", "https://example.test/three"))));
        when(rows.findByGroupName("group")).thenReturn(List.of(row("one", Map.of("id", "one", "title", "Old"))));
        // two 同時在文字清單與分頁資料中，只爬一次並使用 URL
        var requests = List.of(new SpiderReqTO("detail", null, List.of("one")),
                new SpiderReqTO("detail", "https://example.test/two", List.of("two", "https://example.test/two")),
                new SpiderReqTO("detail", "https://example.test/three",
                        List.of("three", "https://example.test/three")));
        when(spiders.executeBatch("detail", requests)).thenReturn(completed("{\"title\":\"1\"}",
                "{\"title\":\"2\"}", "{\"title\":\"3\"}"));

        String message = service.forceRefreshDataByGroup("group");

        assertEquals("已刷新 3 個資料集，爬取成功 3 筆、查無資料 0 筆", message);
        verify(spiders, times(1)).executeBatch(any(), any());
        verify(spiders, never()).executePaginationGroups(any(), anyBoolean(), any());
        assertEquals(Map.of("dataset", List.of("one", "two"), "page", List.of("two", "three"),
                "every", List.of("one", "two", "three")), savedGroupDatasetKeys());
    }

    @Test
    void stoppedForceRefreshByGroupSavesRowsWithoutRebuildingDatasets() throws Exception {
        groupDatasets();
        when(spiders.executeBatch(eq("detail"), anyList()))
                .thenReturn(new SpiderBatchResultTO(List.of("{\"title\":\"1\"}"), Set.of(), "timeout"));

        assertThrows(LsbException.class, () -> service.forceRefreshDataByGroup("group"));

        assertEquals(List.of("one"), savedGroupKeys());
        verifyNoInteractions(datasetRows);
    }

    /** 群組內有 text（one、two）、pagination、all 三種 Dataset。 */
    private void groupDatasets() {
        var pageConfig = new DatasetConfig();
        pageConfig.setType(Global.DatasetConfigType.pagination);
        pageConfig.setGroupName("group");
        pageConfig.setSpiderPaginationId("list");
        pageConfig.setUrlKey("$.link");
        var page = new Dataset();
        page.setName("page");
        page.setConfig(pageConfig);
        var everyConfig = new DatasetConfig();
        everyConfig.setType(Global.DatasetConfigType.all);
        everyConfig.setGroupName("group");
        var every = new Dataset();
        every.setName("every");
        every.setConfig(everyConfig);
        var text = datasets.findById("dataset").orElseThrow();
        when(datasets.findByGroupName("group")).thenReturn(List.of(text, page, every));
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<Object>> savedGroupDatasetKeys() {
        ArgumentCaptor<Iterable<DatasetData>> saved = ArgumentCaptor.forClass(Iterable.class);
        verify(datasetRows).saveAll(saved.capture());
        Map<String, List<Object>> keysByDataset = new HashMap<>();
        for (DatasetData data : saved.getValue()) {
            keysByDataset.put(data.getDatasetName(), data.getData().stream().map(item -> item.get("id")).toList());
        }
        return keysByDataset;
    }

    @SuppressWarnings("unchecked")
    private List<String> savedGroupKeys() {
        ArgumentCaptor<Iterable<GroupDatasetData>> saved = ArgumentCaptor.forClass(Iterable.class);
        verify(rows).saveAll(saved.capture());
        List<String> keys = new ArrayList<>();
        saved.getValue().forEach(row -> keys.add(row.getPrimeValue()));
        return keys;
    }

    private static SpiderBatchResultTO completed(String... results) {
        return new SpiderBatchResultTO(List.of(results), Set.of(), null);
    }
}
