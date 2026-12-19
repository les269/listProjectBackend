package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.domain.dataset.GroupDatasetDataTO;

import java.io.IOException;
import java.util.List;

public interface GroupDatasetDataService {
    GroupDatasetDataTO getGroupDatasetData(String groupName, String primeValue);
    boolean existGroupDatasetData(String groupName, String primeValue);
    List<GroupDatasetDataTO> getAllGroupDatasetData(String groupName);
    List<GroupDatasetDataTO> getAllGroupDatasetDataOnlyPrimeValue(String groupName);
    void updateGroupDatasetData(GroupDatasetDataTO req);
    void updateGroupDatasetDataList(List<GroupDatasetDataTO> req);
    void deleteGroupDatasetData(String groupName, String primeValue);
    /** 批次刪除，不存在的主鍵忽略，回傳實際刪除的筆數。 */
    int deleteGroupDatasetDataList(String groupName, List<String> primeValues);
    String deleteGroupDatasetDataForImage(String groupName, String primeValue) throws IOException;
}
