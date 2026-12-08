package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;

import java.util.List;

/**
 * 把耗時的爬蟲動作包成背景任務送出，決定每種動作的鎖：
 * <ul>
 * <li>分頁爬蟲：PAGINATION:{spiderPaginationId}，不分 groupId，全部執行與單一 group 互斥</li>
 * <li>刷新 dataset：DATASET:{name}</li>
 * <li>刷新群組（兩種）：GROUP:{groupName} 加上所有綁定此群組的 DATASET:{name}</li>
 * </ul>
 * 鎖與進行中任務有交集時拋出 409。
 */
public interface SpiderJobLaunchService {

    SpiderJobTO launchPagination(String spiderPaginationId, boolean force, String groupId);

    SpiderJobTO launchDatasetRefresh(String datasetName);

    /** 每個 dataset 各建立一個任務，整批送出：任何一個被鎖住時全部不送出。 */
    List<SpiderJobTO> launchDatasetListRefresh(List<String> datasetNames);

    /** 刷新群組內所有 all 類型的 dataset（/api/dataset/group/refresh）。 */
    SpiderJobTO launchDatasetGroupRefresh(String groupName);

    /** 刷新群組資料（/api/group-dataset/refresh）。 */
    SpiderJobTO launchGroupDatasetRefresh(String groupName);
}
