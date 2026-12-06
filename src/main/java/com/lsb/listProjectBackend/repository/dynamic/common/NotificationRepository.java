package com.lsb.listProjectBackend.repository.dynamic.common;

import com.lsb.listProjectBackend.entity.dynamic.common.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, String> {
    @Query(value = "SELECT * FROM notification ORDER BY updated_time DESC, notification_id DESC LIMIT :limit",
            nativeQuery = true)
    List<Notification> findLatest(@Param("limit") int limit);

    @Query(value = "SELECT * FROM notification WHERE read_time IS NULL", nativeQuery = true)
    List<Notification> findUnread();

    @Query(value = "SELECT COUNT(*) FROM notification WHERE read_time IS NULL", nativeQuery = true)
    long countUnread();

    @Query(value = "SELECT * FROM notification WHERE dedup_key = :dedupKey", nativeQuery = true)
    Optional<Notification> findByDedupKey(@Param("dedupKey") String dedupKey);

    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE notification SET read_time = :readTime, occurrence_count = 0 "
            + "WHERE read_time IS NULL AND notification_id IN (:ids)", nativeQuery = true)
    int markRead(@Param("ids") Collection<String> ids, @Param("readTime") LocalDateTime readTime);
}
