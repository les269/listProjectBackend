package com.lsb.listProjectBackend.repository.dynamic.dataset;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.lsb.listProjectBackend.entity.dynamic.dataset.Dataset;

/**
 * {@code config ->> 'key'} 在 SQLite（3.38+）與 PostgreSQL（JSONB）語法相同。
 */
public interface DatasetRepository extends JpaRepository<Dataset, String> {

    @Query(value = "select * from dataset where config ->> 'groupName' = :groupName order by name",
            nativeQuery = true)
    List<Dataset> findByGroupName(@Param("groupName") String groupName);

    @Query(value = "select name from dataset where config ->> 'groupName' = :groupName order by name",
            nativeQuery = true)
    List<String> findNameListByGroupName(@Param("groupName") String groupName);

    @Query(value = "select * from dataset where config ->> 'groupName' = :groupName"
            + " and config ->> 'type' = :type order by name", nativeQuery = true)
    List<Dataset> findByGroupNameAndType(@Param("groupName") String groupName, @Param("type") String type);
}
