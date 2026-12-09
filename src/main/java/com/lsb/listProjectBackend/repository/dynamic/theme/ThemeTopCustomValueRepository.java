package com.lsb.listProjectBackend.repository.dynamic.theme;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeTopCustomValue;
import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeTopCustomValuePK;

import java.util.List;

public interface ThemeTopCustomValueRepository extends JpaRepository<ThemeTopCustomValue, ThemeTopCustomValuePK> {
    @Query(value = "select * from theme_top_custom_value where header_id=:headerId ", nativeQuery = true)
    List<ThemeTopCustomValue> findByHeaderId(@Param("headerId") String headerId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM theme_top_custom_value WHERE header_id = :headerId", nativeQuery = true)
    void deleteByHeaderId(@Param("headerId") String headerId);
}
