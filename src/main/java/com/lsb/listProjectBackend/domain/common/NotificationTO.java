package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.utils.Global;

import java.time.Instant;
import java.util.Map;

public record NotificationTO(String notificationId, Global.NotificationType type,
        Global.NotificationSeverity severity, String message, Map<String, Object> params, String dedupKey,
        Integer occurrenceCount, Instant readTime, Instant createdTime, Instant updatedTime) {
}
