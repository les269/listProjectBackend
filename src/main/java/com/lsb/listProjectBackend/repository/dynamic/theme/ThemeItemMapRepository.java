package com.lsb.listProjectBackend.repository.dynamic.theme;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeItemMap;
import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeItemMapPK;

public interface ThemeItemMapRepository extends JpaRepository<ThemeItemMap, ThemeItemMapPK> {
    @Query(value = "SELECT COUNT(*) FROM theme_item_map WHERE item_id = :itemId AND type = :type", nativeQuery = true)
    int existsByItemIdAndType(@Param("itemId") String itemId, @Param("type") String type);

    @Query(value = "SELECT * FROM theme_item_map WHERE type = :type", nativeQuery = true)
    List<ThemeItemMap> findAllByType(@Param("type") String type);

    @Query(value = "SELECT * FROM theme_item_map WHERE header_id = :headerId", nativeQuery = true)
    List<ThemeItemMap> findAllByHeaderId(@Param("headerId") String headerId);

    @Query(value = "SELECT m.item_id, m.header_id, m.type, t.json FROM theme_item_map m JOIN theme_item t ON t.item_id = m.item_id AND t.type = m.type WHERE m.type = :type", nativeQuery = true)
    List<ThemeItemMapWithItem> findAllWithItemByType(@Param("type") String type);
}
