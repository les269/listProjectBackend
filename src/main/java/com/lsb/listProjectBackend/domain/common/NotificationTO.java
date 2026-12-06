package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.utils.Global;

import java.time.LocalDateTime;
import java.util.Map;

public record NotificationTO(String notificationId, Global.NotificationType type,
        Global.NotificationSeverity severity, String message, Map<String, Object> params, String dedupKey,
        Integer occurrenceCount, LocalDateTime readTime, LocalDateTime createdTime, LocalDateTime updatedTime) {
}
