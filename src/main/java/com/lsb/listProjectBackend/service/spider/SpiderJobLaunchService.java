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

    /** force 為 true 時來源內已取得的主鍵也全部重爬，分頁爬蟲同樣強制執行。 */
    SpiderJobTO launchDatasetRefresh(String datasetName, boolean force);

    /** 每個 dataset 各建立一個任務，整批送出：任何一個被鎖住時全部不送出。 */
    List<SpiderJobTO> launchDatasetListRefresh(List<String> datasetNames, boolean force);

    /**
     * 刷新群組內的 dataset（/api/dataset/group/refresh）：
     * force 為 false 時只重建 all 類型；true 時重爬並重建所有 dataset。
     */
    SpiderJobTO launchDatasetGroupRefresh(String groupName, boolean force);

    /** 刷新群組資料（/api/group-dataset/refresh）；force 為 true 時刪除 API 已不回傳的資料。 */
    SpiderJobTO launchGroupDatasetRefresh(String groupName, boolean force);
}
