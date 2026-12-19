package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.domain.dataset.GroupDatasetTO;

import java.util.List;

public interface GroupDatasetService {
    GroupDatasetTO getGroupDataset(String groupName);
    boolean existGroupDataset(String groupName);
    List<GroupDatasetTO> getAllGroupDataset();
    void updateGroupDataset(GroupDatasetTO req);
    void deleteGroupDataset(String groupName);
    /**
     * API 群組呼叫全部 API 並更新資料，單一 API 失敗時略過，回傳結果摘要。
     * 其他類型不動作：Spider 群組的資料由 dataset 刷新時補齊。
     */
    String refreshApiGroupDataset(String groupName);
    /**
     * 同 {@link #refreshApiGroupDataset}，並刪除 API 已不回傳的資料，回傳結果摘要。
     * 任何一個 API 失敗或沒有資料時拋出例外，不寫入也不刪除。
     */
    String syncApiGroupDataset(String groupName) throws Exception;
}
