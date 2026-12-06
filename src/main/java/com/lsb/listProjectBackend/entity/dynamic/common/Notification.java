package com.lsb.listProjectBackend.entity.dynamic.common;

import com.lsb.listProjectBackend.utils.Global;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@Entity
@Table(name = "notification")
public class Notification implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "notification_id", nullable = false)
    private String notificationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private Global.NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false)
    private Global.NotificationSeverity severity;

    @Column(name = "message", nullable = false)
    private String message;

    @Column(name = "params", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> params;

    /** 相同 key 的通知合併為一筆；null 表示不合併。 */
    @Column(name = "dedup_key")
    private String dedupKey;

    /** 上次已讀後累積的發生次數，已讀時歸 0。 */
    @Column(name = "occurrence_count", nullable = false)
    private Integer occurrenceCount;

    @Column(name = "read_time")
    private LocalDateTime readTime;

    @CreationTimestamp
    @Column(name = "created_time", nullable = false, updatable = false)
    private LocalDateTime createdTime;

    @UpdateTimestamp
    @Column(name = "updated_time", nullable = false)
    private LocalDateTime updatedTime;
}
