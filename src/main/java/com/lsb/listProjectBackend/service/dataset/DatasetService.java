package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.domain.dataset.DatasetDataTO;
import com.lsb.listProjectBackend.domain.dataset.DatasetQuickRefreshTO;
import com.lsb.listProjectBackend.domain.dataset.DatasetTO;

import java.util.List;
import java.util.Map;

public interface DatasetService {
    List<DatasetTO> getAllDataset();
    /** 取得群組內的所有 Dataset，依名稱排序。 */
    List<DatasetTO> getDatasetListByGroup(String groupName);
    /** 取得群組內所有 Dataset 的名稱，依名稱排序。 */
    List<String> getDatasetNameListByGroup(String groupName);
    void updateDataset(DatasetTO req);
    void deleteDataset(String name);
    DatasetTO getDataset(String name);
    /** 一次讀取多個 Dataset，不存在的名稱忽略。 */
    List<DatasetTO> getDatasetListByNameList(List<String> nameList);
    DatasetDataTO getDatasetDataByName(String name);
    List<DatasetDataTO> getDatasetDataByNameList(List<String> nameList);
    boolean existDataset(String name);
    /** 刷新 Dataset；pagination 類型會先執行分頁爬蟲。 */
    void refreshData(String name) throws Exception;
    /** 刷新群組內所有 all 類型的 Dataset，只查詢一次群組資料並批次寫入，回傳已刷新的名稱。 */
    List<String> refreshDataByGroup(String groupName) throws Exception;
    Map<String,Object> quickRefresh(DatasetQuickRefreshTO to) throws Exception;
}
