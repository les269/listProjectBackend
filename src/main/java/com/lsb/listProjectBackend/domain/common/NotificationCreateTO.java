package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.utils.Global;

import java.util.Map;

/** 一次事件；相同 dedupKey 的事件會合併到同一筆通知並累加次數，dedupKey 為 null 則各自新增。 */
public record NotificationCreateTO(Global.NotificationType type, Global.NotificationSeverity severity,
        String message, Map<String, Object> params, String dedupKey) {
}
