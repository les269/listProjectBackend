package com.lsb.listProjectBackend;

import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.domain.dataset.DatasetTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.*;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition;
import com.lsb.listProjectBackend.mapper.dataset.DatasetMapper;
import com.lsb.listProjectBackend.repository.dynamic.dataset.*;
import com.lsb.listProjectBackend.service.dataset.DatasetFilingService;
import com.lsb.listProjectBackend.service.dataset.DatasetRowBuilder;
import com.lsb.listProjectBackend.service.dataset.DatasetServiceImpl;
import com.lsb.listProjectBackend.service.dataset.DatasetSourceReader;
import com.lsb.listProjectBackend.service.dataset.DatasetSpiderCrawler;
import com.lsb.listProjectBackend.service.dataset.GroupDatasetService;
import com.lsb.listProjectBackend.utils.ConditionUtils;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DatasetGroupFilterTest {

    private static ExtractionCondition condition(Global.ExtractionStepCondition type, String key, String value) {
        var condition = new ExtractionCondition();
        condition.setConditionType(type);
        condition.setKey(key);
        condition.setValue(value);
        return condition;
    }

    private static DatasetField fixed(String key, String template) {
        var field = new DatasetField();
        field.setType(Global.DatasetFieldType.fixedString);
        field.setKey(key);
        field.setFixedString(template);
        return field;
    }

    private static GroupDatasetData row(String primeValue, Map<String, Object> json) {
        var row = new GroupDatasetData();
        row.setGroupName("anime");
        row.setPrimeValue(primeValue);
        row.setJson(new HashMap<>(json));
        return row;
    }

    private static Dataset dataset(String name, String groupName, Global.DatasetConfigType type,
            List<ExtractionCondition> filters) {
        var config = new DatasetConfig();
        config.setGroupName(groupName);
        config.setType(type);
        config.setExtractionConditions(filters);
        config.setFieldList(new ArrayList<>());
        var dataset = new Dataset();
        dataset.setName(name);
        dataset.setConfig(config);
        return dataset;
    }

    @Nested
    class Conditions {
        private final Map<String, Object> json = Map.of("year", 2024, "yearText", "2019",
                "scores", List.of("3", "8"), "title", "abc");

        private boolean check(Global.ExtractionStepCondition type, String key, String value) {
            return ConditionUtils.matches(condition(type, key, value), JsonPath.parse(json));
        }

        @Test
        void comparesNumbersAndNumericStrings() {
            assertTrue(check(Global.ExtractionStepCondition.GREATER_THAN_OR_EQUAL, "$.year", "2024"));
            assertFalse(check(Global.ExtractionStepCondition.GREATER_THAN_OR_EQUAL, "$.year", "2025"));
            assertTrue(check(Global.ExtractionStepCondition.LESS_THAN_OR_EQUAL, "$.yearText", "2020"));
            assertTrue(check(Global.ExtractionStepCondition.GREATER_THAN_OR_EQUAL, "$.scores", "5"));
            assertFalse(check(Global.ExtractionStepCondition.GREATER_THAN_OR_EQUAL, "$.scores", "9"));
        }

        @Test
        void nonNumericOrMissingValuesDoNotMatchComparisons() {
            assertFalse(check(Global.ExtractionStepCondition.GREATER_THAN_OR_EQUAL, "$.title", "1"));
            assertFalse(check(Global.ExtractionStepCondition.LESS_THAN_OR_EQUAL, "$.missing", "1"));
            assertFalse(check(Global.ExtractionStepCondition.LESS_THAN_OR_EQUAL, "$.year", "abc"));
        }

        @Test
        void equalsSupportsNumbersAndPlainKeys() {
            assertTrue(check(Global.ExtractionStepCondition.EQUALS, "$.year", "2024"));
            assertTrue(check(Global.ExtractionStepCondition.EQUALS, "title", "abc"));
            assertTrue(ConditionUtils.matches(null, JsonPath.parse(json)));
        }
    }

    @Nested
    class Refresh {
        private final DatasetRepository datasets = mock(DatasetRepository.class);
        private final GroupDatasetRepository groups = mock(GroupDatasetRepository.class);
        private final GroupDatasetDataRepository rows = mock(GroupDatasetDataRepository.class);
        private final DatasetDataRepository datasetRows = mock(DatasetDataRepository.class);
        private final GroupDatasetService groupService = mock(GroupDatasetService.class);
        private final DatasetServiceImpl service = new DatasetServiceImpl(datasets, rows, groups, groupService,
                null, null, new DatasetSourceReader(null), new DatasetFilingService(),
                new DatasetSpiderCrawler(null, rows, null), new DatasetRowBuilder(), datasetRows, null, null, null);
        private final GroupDatasetConfig groupConfig = new GroupDatasetConfig();
        private final List<GroupDatasetData> groupRows = List.of(
                row("a", Map.of("id", "a", "year", "2024", "title", "A")),
                row("b", Map.of("id", "b", "year", "2023", "title", "B")),
                row("c", Map.of("id", "c", "year", "2024", "title", "C")));

        @BeforeEach
        void setup() {
            groupConfig.setByKey("id");
            groupConfig.setCommonFieldList(List.of(fixed("label", "[${year}] ${title}"),
                    fixed("note", "common")));
            var group = new GroupDataset();
            group.setGroupName("anime");
            group.setConfig(groupConfig);
            when(groups.findById("anime")).thenReturn(Optional.of(group));
            when(rows.findByGroupName("anime")).thenReturn(groupRows);
        }

        @SuppressWarnings("unchecked")
        private List<DatasetData> savedAll() {
            ArgumentCaptor<Iterable<DatasetData>> captor = ArgumentCaptor.forClass(Iterable.class);
            verify(datasetRows).saveAll(captor.capture());
            var list = new ArrayList<DatasetData>();
            captor.getValue().forEach(list::add);
            return list;
        }

        @Test
        void allTypeFiltersRowsAndAppliesCommonThenOwnFields() throws Exception {
            var target = dataset("anime-2024", "anime", Global.DatasetConfigType.all,
                    List.of(condition(Global.ExtractionStepCondition.EQUALS, "$.year", "2024")));
            target.getConfig().setFieldList(List.of(fixed("note", "own ${label}"), fixed("id", "changed")));
            when(datasets.findById("anime-2024")).thenReturn(Optional.of(target));

            service.refreshData("anime-2024", false);

            var captor = ArgumentCaptor.forClass(DatasetData.class);
            verify(datasetRows).save(captor.capture());
            var data = captor.getValue().getData();
            assertEquals(List.of("a", "c"), data.stream().map(x -> x.get("id")).toList());
            assertEquals("[2024] A", data.getFirst().get("label"));
            // 同 key 以 Dataset 欄位為準，且可引用共用欄位的結果
            assertEquals("own [2024] A", data.getFirst().get("note"));
            // 自訂欄位不能改變主鍵
            assertEquals("a", data.getFirst().get("id"));
            // 不修改群組資料本身
            assertFalse(groupRows.getFirst().getJson().containsKey("label"));
        }

        @Test
        void refreshByGroupQueriesOnceAndSavesOnlyAllTypeDatasetsOfGroup() throws Exception {
            var y2024 = dataset("anime-2024", "anime", Global.DatasetConfigType.all,
                    List.of(condition(Global.ExtractionStepCondition.EQUALS, "$.year", "2024")));
            var old = dataset("anime-old", "anime", Global.DatasetConfigType.all,
                    List.of(condition(Global.ExtractionStepCondition.LESS_THAN_OR_EQUAL, "$.year", "2023")));
            when(datasets.findByGroupNameAndType("anime", "all")).thenReturn(List.of(y2024, old));

            var refreshed = service.refreshDataByGroup("anime");

            assertEquals(List.of("anime-2024", "anime-old"), refreshed);
            verify(datasets, never()).findAll();
            verify(rows, times(1)).findByGroupName("anime");
            verify(groupService).refreshApiGroupDataset("anime");
            verify(datasetRows, never()).save(any());
            var saved = savedAll();
            assertEquals(List.of("anime-2024", "anime-old"), saved.stream().map(DatasetData::getDatasetName).toList());
            assertEquals(List.of("a", "c"), saved.get(0).getData().stream().map(x -> x.get("id")).toList());
            assertEquals(List.of("b"), saved.get(1).getData().stream().map(x -> x.get("id")).toList());
        }

        @Test
        void refreshByGroupWithoutAllTypeDatasetsDoesNothing() throws Exception {
            when(datasets.findByGroupNameAndType("anime", "all")).thenReturn(List.of());

            assertEquals(List.of(), service.refreshDataByGroup("anime"));
            verifyNoInteractions(rows, datasetRows, groupService);
        }
    }

    @Nested
    class GroupQuery {
        private final DatasetRepository datasets = mock(DatasetRepository.class);
        private final DatasetMapper datasetMapper = mock(DatasetMapper.class);
        private final DatasetServiceImpl service = new DatasetServiceImpl(datasets, null, null, null,
                null, null, null, null, null, null, null, null, datasetMapper, null);

        @Test
        void getQueriesDatasetsByGroup() {
            var list = List.of(dataset("a", "anime", Global.DatasetConfigType.all, null));
            when(datasets.findByGroupName("anime")).thenReturn(list);
            var expected = List.of(new DatasetTO("a", null, null, null));
            when(datasetMapper.toDomainList(list)).thenReturn(expected);

            assertEquals(expected, service.getDatasetListByGroup("anime"));
            verify(datasets, never()).findAll();
        }
    }
}
