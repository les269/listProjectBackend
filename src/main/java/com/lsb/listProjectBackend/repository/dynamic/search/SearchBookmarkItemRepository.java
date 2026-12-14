package com.lsb.listProjectBackend.repository.dynamic.search;

import com.lsb.listProjectBackend.entity.dynamic.search.SearchBookmarkItem;
import com.lsb.listProjectBackend.entity.dynamic.search.SearchBookmarkItemPK;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface SearchBookmarkItemRepository extends JpaRepository<SearchBookmarkItem, SearchBookmarkItemPK> {
    List<SearchBookmarkItem> findAllById(String id);

    void deleteAllById(String id);

    @Query("SELECT COALESCE(MAX(item.seq), 0) FROM SearchBookmarkItem item WHERE item.id = :id")
    Integer findMaxSeqById(@Param("id") String id);

    /** value 是主鍵的一部分，無法透過 save 修改，改用 bulk update；seq 與 createdTime 不變。 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE SearchBookmarkItem item
            SET item.value = :newValue, item.updatedTime = :updatedTime
            WHERE item.id = :id AND item.value = :oldValue
            """)
    int updateValue(@Param("id") String id, @Param("oldValue") String oldValue,
            @Param("newValue") String newValue, @Param("updatedTime") LocalDateTime updatedTime);
}
