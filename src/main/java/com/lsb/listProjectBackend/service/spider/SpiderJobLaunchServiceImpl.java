package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.dataset.DatasetTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobRequest;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.service.dataset.DatasetService;
import com.lsb.listProjectBackend.service.dataset.GroupDatasetService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 不直接存取 repository，因此不需要 @UseDynamic：
 * 任務內容呼叫的都是注入的 service（Spring proxy），在背景執行緒中也會各自切換到目前的 dynamic DB。
 * 任務進行中禁止切換資料庫，所以送出時與執行時使用的是同一個 DB。
 */
@Service
@RequiredArgsConstructor
public class SpiderJobLaunchServiceImpl implements SpiderJobLaunchService {
    private final SpiderJobService spiderJobService;
    private final SpiderService spiderService;
    private final SpiderPaginationService spiderPaginationService;
    private final DatasetService datasetService;
    private final GroupDatasetService groupDatasetService;

    @Override
    public SpiderJobTO launchPagination(String spiderPaginationId, boolean force, String groupId) {
        if (Utils.isBlank(spiderPaginationId) || spiderPaginationService.getById(spiderPaginationId) == null) {
            throw new LsbException(ErrorCode.SPIDER_PAGINATION_NOT_FOUND, "spiderPaginationId", spiderPaginationId);
        }
        String targetGroupId = Utils.isBlank(groupId) ? null : groupId;
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("spiderPaginationId", spiderPaginationId);
        params.put("force", force);
        if (targetGroupId != null) {
            params.put("groupId", targetGroupId);
        }
        String description = "分頁爬蟲 " + spiderPaginationId + (targetGroupId == null ? "" : "（" + targetGroupId + "）");
        return spiderJobService.submit(List.of(new SpiderJobRequest(Global.SpiderJobType.PAGINATION, description,
                List.of(Global.SPIDER_JOB_LOCK_PAGINATION + spiderPaginationId), params,
                () -> "共 " + spiderService.executePagination(spiderPaginationId, force, targetGroupId).size()
                        + " 筆資料")))
                .getFirst();
    }

    @Override
    public SpiderJobTO launchDatasetRefresh(String datasetName) {
        if (Utils.isBlank(datasetName) || !datasetService.existDataset(datasetName)) {
            throw new LsbException(ErrorCode.DATASET_NOT_FOUND, "datasetName", datasetName);
        }
        return launchDatasetListRefresh(List.of(datasetName)).getFirst();
    }

    @Override
    public List<SpiderJobTO> launchDatasetListRefresh(List<String> datasetNames) {
        if (Utils.isEmpty(datasetNames)) {
            return List.of();
        }
        datasetNames = datasetNames.stream().filter(Objects::nonNull).distinct().toList();
        Map<String, String> spiderPaginationIdByName = spiderPaginationIdByDatasetName(datasetNames);
        List<SpiderJobRequest> requests = new ArrayList<>();
        for (String datasetName : datasetNames) {
            requests.add(datasetRefreshRequest(datasetName, spiderPaginationIdByName.get(datasetName)));
        }
        return spiderJobService.submit(requests);
    }

    /** pagination 類型在任務內會執行分頁爬蟲，回傳這些 dataset 的 name → spiderPaginationId。 */
    private Map<String, String> spiderPaginationIdByDatasetName(List<String> datasetNames) {
        Map<String, String> result = new LinkedHashMap<>();
        for (DatasetTO dataset : datasetService.getDatasetListByNameList(datasetNames)) {
            DatasetConfig config = dataset.config();
            if (config != null && config.getType() == Global.DatasetConfigType.pagination
                    && Utils.isNotBlank(config.getSpiderPaginationId())) {
                result.put(dataset.name(), config.getSpiderPaginationId());
            }
        }
        return result;
    }

    /** spiderPaginationId 不為 null 時一併佔用分頁爬蟲的鎖。 */
    private SpiderJobRequest datasetRefreshRequest(String datasetName, String spiderPaginationId) {
        List<String> lockKeys = new ArrayList<>();
        lockKeys.add(Global.SPIDER_JOB_LOCK_DATASET + datasetName);
        if (spiderPaginationId != null) {
            lockKeys.add(Global.SPIDER_JOB_LOCK_PAGINATION + spiderPaginationId);
        }
        SpiderJobTask task = () -> {
            datasetService.refreshData(datasetName);
            return "已刷新";
        };
        return new SpiderJobRequest(Global.SpiderJobType.DATASET, "刷新資料集 " + datasetName, lockKeys,
                Map.of("datasetName", datasetName), task);
    }

    @Override
    public SpiderJobTO launchDatasetGroupRefresh(String groupName) {
        List<String> lockKeys = groupLockKeys(groupName);
        return spiderJobService.submit(List.of(new SpiderJobRequest(Global.SpiderJobType.DATASET_GROUP,
                "刷新群組資料集 " + groupName, lockKeys, Map.of("groupName", groupName),
                () -> {
                    List<String> refreshedNames = datasetService.refreshDataByGroup(groupName);
                    return "已刷新 " + refreshedNames.size() + " 個資料集"
                            + (refreshedNames.isEmpty() ? "" : "：" + String.join("、", refreshedNames));
                })))
                .getFirst();
    }

    @Override
    public SpiderJobTO launchGroupDatasetRefresh(String groupName) {
        List<String> lockKeys = groupLockKeys(groupName);
        return spiderJobService.submit(List.of(new SpiderJobRequest(Global.SpiderJobType.GROUP_DATASET,
                "刷新群組 " + groupName, lockKeys, Map.of("groupName", groupName),
                () -> {
                    groupDatasetService.refreshGroupDataset(groupName);
                    return "已刷新群組資料";
                })))
                .getFirst();
    }

    /** 群組刷新會鎖住群組本身與所有綁定此群組的 dataset。 */
    private List<String> groupLockKeys(String groupName) {
        if (Utils.isBlank(groupName) || !groupDatasetService.existGroupDataset(groupName)) {
            throw new LsbException(ErrorCode.GROUP_DATASET_NOT_FOUND, "groupName", groupName);
        }
        List<String> lockKeys = new ArrayList<>();
        lockKeys.add(Global.SPIDER_JOB_LOCK_GROUP + groupName);
        datasetService.getDatasetNameListByGroup(groupName).stream()
                .map(datasetName -> Global.SPIDER_JOB_LOCK_DATASET + datasetName)
                .forEach(lockKeys::add);
        return lockKeys;
    }
}
