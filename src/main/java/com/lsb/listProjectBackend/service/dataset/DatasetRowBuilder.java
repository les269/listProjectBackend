package com.lsb.listProjectBackend.service.dataset;

import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.entity.dynamic.dataset.Dataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetField;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition;
import com.lsb.listProjectBackend.utils.ConditionUtils;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

/** 將群組資料整理成 Dataset 資料列；只處理記憶體中的資料，不存取資料庫。 */
@Service
public class DatasetRowBuilder {

    /** 取出屬於此 Dataset 來源的群組資料並整理成清單；all 類型使用全部群組資料。 */
    public DatasetData buildDatasetData(Dataset dataset, DatasetSource source, GroupDatasetConfig groupConfig,
            Map<String, GroupDatasetData> rowByKey) {
        boolean allType = dataset.getConfig().getType() == Global.DatasetConfigType.all;
        List<GroupDatasetData> rows = rowByKey.values().stream()
                .filter(row -> allType || source.targetByKey().containsKey(row.getPrimeValue()))
                .toList();
        DatasetData datasetData = new DatasetData();
        datasetData.setDatasetName(dataset.getName());
        datasetData.setData(buildDatasetRows(rows, dataset.getConfig(), groupConfig, source.fileByName()));
        return datasetData;
    }

    public DatasetData buildAllTypeDatasetData(Dataset dataset, GroupDatasetConfig groupConfig,
            List<GroupDatasetData> groupRows) {
        DatasetData datasetData = new DatasetData();
        datasetData.setDatasetName(dataset.getName());
        datasetData.setData(buildDatasetRows(groupRows, dataset.getConfig(), groupConfig, Map.of()));
        return datasetData;
    }

    /**
     * 將群組資料整理成 Dataset 資料列：複製 json 並補上主鍵、套用過濾條件、
     * 依序套用共用欄位與 Dataset 欄位，最後再補正主鍵（自訂欄位不能改變主鍵）。
     * 只處理記憶體中的資料，不存取資料庫；不修改群組資料本身。
     */
    public List<Map<String, Object>> buildDatasetRows(List<GroupDatasetData> groupRows,
            DatasetConfig datasetConfig, GroupDatasetConfig groupConfig, Map<String, File> fileByName) {
        String byKey = groupConfig != null && Utils.isNotBlank(groupConfig.getByKey())
                ? groupConfig.getByKey()
                : null;
        List<DatasetField> fields = mergeFieldList(groupConfig, datasetConfig);
        List<ExtractionCondition> filters = Optional.ofNullable(datasetConfig.getExtractionConditions())
                .orElse(List.of()).stream()
                .filter(x -> x != null && x.getConditionType() != null)
                .toList();
        boolean fileType = datasetConfig.getType() == Global.DatasetConfigType.file
                || datasetConfig.getType() == Global.DatasetConfigType.folder;
        List<Map<String, Object>> result = new ArrayList<>();
        for (GroupDatasetData row : groupRows) {
            Map<String, Object> json = datasetRowJson(row, groupConfig);
            if (!matchesFilter(json, filters)) {
                continue;
            }
            File file = fileType ? fileByName.get(row.getPrimeValue()) : null;
            for (DatasetField field : fields) {
                json.put(field.getKey(), fieldValue(field, json, file));
            }
            if (byKey != null) {
                json.put(byKey, row.getPrimeValue());
            }
            result.add(json);
        }
        return result;
    }

    private Map<String, Object> datasetRowJson(GroupDatasetData row, GroupDatasetConfig config) {
        Map<String, Object> json = new LinkedHashMap<>();
        if (row.getJson() != null) {
            json.putAll(row.getJson());
        }
        if (config != null && Utils.isNotBlank(config.getByKey())) {
            json.put(config.getByKey(), row.getPrimeValue());
        }
        return json;
    }

    /** 共用欄位在前、Dataset 欄位在後；同 key 時以 Dataset 欄位為準。 */
    private List<DatasetField> mergeFieldList(GroupDatasetConfig groupConfig, DatasetConfig datasetConfig) {
        List<DatasetField> own = Optional.ofNullable(datasetConfig.getFieldList()).orElse(List.of()).stream()
                .filter(x -> x != null && x.getType() != null)
                .toList();
        Set<String> ownKeys = own.stream().map(DatasetField::getKey).collect(Collectors.toSet());
        List<DatasetField> merged = new ArrayList<>();
        if (groupConfig != null && groupConfig.getCommonFieldList() != null) {
            groupConfig.getCommonFieldList().stream()
                    .filter(x -> x != null && x.getType() != null && !ownKeys.contains(x.getKey()))
                    .forEach(merged::add);
        }
        merged.addAll(own);
        return merged;
    }

    private boolean matchesFilter(Map<String, Object> json, List<ExtractionCondition> filters) {
        if (filters.isEmpty()) {
            return true;
        }
        var context = JsonPath.parse(json);
        return filters.stream().allMatch(x -> ConditionUtils.matches(x, context));
    }

    private String fieldValue(DatasetField field, Map<String, Object> json, File file) {
        String value = switch (field.getType()) {
            case fileName -> file == null ? "" : file.getName();
            case fileSize -> file == null ? "" : file.length() + "";
            case path -> file == null ? "" : file.getAbsolutePath();
            case fixedString -> Utils.replaceValue(Objects.toString(field.getFixedString(), ""), json);
        };
        if (field.isUseRegular() && Utils.isNotBlank(field.getReplaceRegular())) {
            value = value.replaceAll(field.getReplaceRegular(), Objects.toString(field.getReplaceRegularTo(), ""));
        }
        return value;
    }
}
