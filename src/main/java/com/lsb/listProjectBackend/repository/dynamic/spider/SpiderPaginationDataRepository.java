package com.lsb.listProjectBackend.repository.dynamic.spider;

import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationData;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationDataPK;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SpiderPaginationDataRepository extends JpaRepository<SpiderPaginationData, SpiderPaginationDataPK> {
    @Query(value = "SELECT * FROM spider_pagination_data WHERE spider_pagination_id = :spiderPaginationId", nativeQuery = true)
    List<SpiderPaginationData> findAllBySpiderPaginationId(@Param("spiderPaginationId") String spiderPaginationId);

    @Query(value = "SELECT * FROM spider_pagination_data WHERE spider_pagination_id IN (:spiderPaginationIds)", nativeQuery = true)
    List<SpiderPaginationData> findAllBySpiderPaginationIdIn(
            @Param("spiderPaginationIds") List<String> spiderPaginationIds);

    @Query(value = "SELECT * FROM spider_pagination_data WHERE spider_pagination_id = :spiderPaginationId AND group_id = :groupId", nativeQuery = true)
    List<SpiderPaginationData> findAllBySpiderPaginationIdAndGroupId(@Param("spiderPaginationId") String spiderPaginationId,
            @Param("groupId") String groupId);

    @Query(value = "SELECT * FROM spider_pagination_data WHERE spider_pagination_id = :spiderPaginationId AND group_id IN (:groupIds)", nativeQuery = true)
    List<SpiderPaginationData> findAllBySpiderPaginationIdAndGroupIdIn(@Param("spiderPaginationId") String spiderPaginationId,
            @Param("groupIds") List<String> groupIds);

    @Query(value = "SELECT DISTINCT group_id FROM spider_pagination_data WHERE spider_pagination_id = :spiderPaginationId ORDER BY group_id", nativeQuery = true)
    List<String> findGroupIdsBySpiderPaginationId(@Param("spiderPaginationId") String spiderPaginationId);
}
