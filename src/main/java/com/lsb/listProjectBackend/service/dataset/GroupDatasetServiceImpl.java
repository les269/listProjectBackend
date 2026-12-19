package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.dataset.GroupDatasetTO;
import com.lsb.listProjectBackend.domain.connection.ApiRequestConfigTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetApi;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.mapper.dataset.GroupDatasetMapper;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetDataRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetRepository;
import com.lsb.listProjectBackend.service.connection.ApiRequestConfigService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.type.TypeReference;

@Slf4j
@UseDynamic
@Service
@RequiredArgsConstructor
public class GroupDatasetServiceImpl implements GroupDatasetService {
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final String NOT_API_GROUP_MESSAGE = "不是 API 群組，資料由 dataset 刷新時補齊";
    private final GroupDatasetRepository groupDatasetRepository;
    private final ApiRequestConfigService apiRequestConfigService;
    private final GroupDatasetDataRepository groupDatasetDataRepository;

    private final GroupDatasetMapper groupDatasetMapper;

    public GroupDatasetTO getGroupDataset(String groupName) {
        return groupDatasetMapper.toDomain(groupDatasetRepository.findById(groupName).orElse(null));
    }

    public boolean existGroupDataset(String groupName) {
        return groupDatasetRepository.existsById(groupName);
    }

    public List<GroupDatasetTO> getAllGroupDataset() {
        return groupDatasetMapper.toDomainList(groupDatasetRepository.findAll());
    }

    public void updateGroupDataset(GroupDatasetTO req) {
        groupDatasetRepository.save(groupDatasetMapper.toEntity(req));
    }

    public void deleteGroupDataset(String groupName) {
        groupDatasetRepository.deleteById(groupName);
    }

    @Override
    public String refreshApiGroupDataset(String groupName) {
        GroupDatasetConfig config = groupDatasetRepository.findById(groupName)
                .map(GroupDataset::getConfig)
                .orElse(null);
        if (config == null || config.getType() != Global.GroupDatasetConfigType.api) {
            return NOT_API_GROUP_MESSAGE;
        }
        String byKey = config.getByKey();
        List<String> apiIds = config.getGroupDatasetApiList().stream()
                .map(GroupDatasetApi::getApiId)
                .toList();
        List<ApiRequestConfigTO> apiRequestConfigList = apiRequestConfigService.getListById(apiIds);
        List<GroupDatasetData> pendingRows = new ArrayList<>();
        JsonNode emptyParams = objectMapper.createObjectNode();
        for (ApiRequestConfigTO apiRequestConfig : apiRequestConfigList) {
            try {
                JsonNode response = apiRequestConfigService.callApiWithParams(apiRequestConfig, emptyParams);
                pendingRows.addAll(toGroupRows(groupName, byKey, response));
            } catch (Exception e) {
                log.warn("API call failed for config: {} - {}", apiRequestConfig.apiId(), e.getMessage());
            }
        }
        if (!pendingRows.isEmpty()) {
            groupDatasetDataRepository.saveAll(pendingRows);
        }
        return "已刷新群組資料，更新 " + pendingRows.size() + " 筆";
    }

    @Override
    public String syncApiGroupDataset(String groupName) throws Exception {
        GroupDatasetConfig config = groupDatasetRepository.findById(groupName)
                .map(GroupDataset::getConfig)
                .orElse(null);
        if (config == null || config.getType() != Global.GroupDatasetConfigType.api) {
            return NOT_API_GROUP_MESSAGE;
        }
        List<String> apiIds = config.getGroupDatasetApiList()
                .stream()
                .map(GroupDatasetApi::getApiId)
                .distinct()
                .toList();
        if (Utils.isEmpty(apiIds)) {
            throw new LsbException(ErrorCode.GROUP_DATASET_API_INCOMPLETE, "detail", "沒有設定 API");
        }
        List<ApiRequestConfigTO> apiRequestConfigList = apiRequestConfigService.getListById(apiIds);
        if (apiRequestConfigList.size() < apiIds.size()) {
            throw new LsbException(ErrorCode.GROUP_DATASET_API_INCOMPLETE, "detail", "部分 API 設定不存在");
        }
        // 任何一個 API 失敗或沒有資料就中止，避免把還存在的資料當成已消失而刪除
        Map<String, GroupDatasetData> rowByKey = new LinkedHashMap<>();
        JsonNode emptyParams = objectMapper.createObjectNode();
        for (ApiRequestConfigTO apiRequestConfig : apiRequestConfigList) {
            List<GroupDatasetData> rows = callRequiredApi(groupName, config.getByKey(), apiRequestConfig,
                    emptyParams);
            for (GroupDatasetData row : rows) {
                rowByKey.put(row.getPrimeValue(), row);
            }
        }
        List<String> removedKeys = groupDatasetDataRepository.findPrimeValuesByGroupName(groupName).stream()
                .filter(primeValue -> !rowByKey.containsKey(primeValue))
                .toList();
        groupDatasetDataRepository.saveAll(rowByKey.values());
        if (!removedKeys.isEmpty()) {
            log.warn("強制刷新群組 {}，刪除 API 已不回傳的主鍵: {}", groupName,
                    objectMapper.writeValueAsString(removedKeys));
            groupDatasetDataRepository.deleteByGroupNameAndPrimeValues(groupName, removedKeys);
        }
        return "已刷新群組資料，更新 " + rowByKey.size() + " 筆、刪除 " + removedKeys.size() + " 筆";
    }

    /** 呼叫 API 並轉成群組資料，失敗或沒有資料時拋出 GROUP_DATASET_API_INCOMPLETE。 */
    private List<GroupDatasetData> callRequiredApi(String groupName, String byKey,
            ApiRequestConfigTO apiRequestConfig, JsonNode params) throws InterruptedException {
        String apiId = apiRequestConfig.apiId();
        List<GroupDatasetData> rows;
        try {
            JsonNode response = apiRequestConfigService.callApiWithParams(apiRequestConfig, params);
            rows = toGroupRows(groupName, byKey, response);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (Exception e) {
            throw new LsbException(ErrorCode.GROUP_DATASET_API_INCOMPLETE,
                    Map.of("detail", apiId + " 呼叫失敗: " + e.getMessage()), e);
        }
        if (rows.isEmpty()) {
            throw new LsbException(ErrorCode.GROUP_DATASET_API_INCOMPLETE, "detail", apiId + " 沒有回傳資料");
        }
        return rows;
    }

    /** 將 API 回應轉成群組資料，沒有主鍵欄位的資料略過。 */
    private List<GroupDatasetData> toGroupRows(String groupName, String byKey, JsonNode response) {
        List<GroupDatasetData> rows = new ArrayList<>();
        for (Map<String, Object> data : datasetRows(response)) {
            if (!data.containsKey(byKey)) {
                continue;
            }
            GroupDatasetData row = new GroupDatasetData();
            row.setGroupName(groupName);
            row.setPrimeValue((String) data.get(byKey));
            row.setJson(data);
            rows.add(row);
        }
        return rows;
    }

    private List<Map<String, Object>> datasetRows(JsonNode response) {
        if (response == null || response.isNull()) {
            return List.of();
        }
        if (response.isObject()) {
            return List.of(objectMapper.convertValue(response, new TypeReference<Map<String, Object>>() {
            }));
        }
        if (response.isArray()) {
            for (var item : response) {
                if (!item.isObject()) {
                    throw new IllegalArgumentException("Dataset API response must contain only JSON objects");
                }
            }
            return objectMapper.convertValue(response, new TypeReference<List<Map<String, Object>>>() {
            });
        }
        throw new IllegalArgumentException("Dataset API response must be a JSON object or an array of objects");
    }
}
