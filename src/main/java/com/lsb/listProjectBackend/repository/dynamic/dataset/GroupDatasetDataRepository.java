package com.lsb.listProjectBackend.repository.dynamic.dataset;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetDataPK;

import java.util.Collection;
import java.util.List;

public interface GroupDatasetDataRepository extends JpaRepository<GroupDatasetData, GroupDatasetDataPK> {
    @Query(value = "select * from group_dataset_data where group_name=:groupName", nativeQuery = true)
    List<GroupDatasetData> findByGroupName(@Param("groupName") String groupName);

    @Query(value = "select '' as group_name,prime_value,'{}' as json,created_time,updated_time from group_dataset_data where group_name=:groupName", nativeQuery = true)
    List<GroupDatasetData> getAllGroupDatasetDataOnlyPrimeValue(@Param("groupName") String groupName);

    @Query(value = "select prime_value from group_dataset_data where group_name=:groupName", nativeQuery = true)
    List<String> findPrimeValuesByGroupName(@Param("groupName") String groupName);

    /** 回傳實際刪除的筆數。交易只包住這次刪除，呼叫端不需要在耗時的 API 呼叫期間保持交易。 */
    @Modifying
    @Transactional("dynamicTransactionManager")
    @Query(value = "delete from group_dataset_data where group_name=:groupName and prime_value in (:primeValues)", nativeQuery = true)
    int deleteByGroupNameAndPrimeValues(@Param("groupName") String groupName,
            @Param("primeValues") Collection<String> primeValues);
}
