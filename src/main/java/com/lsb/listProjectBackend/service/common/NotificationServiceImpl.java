package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.aop.UseDynamicTx;
import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.domain.common.NotificationTO;
import com.lsb.listProjectBackend.entity.dynamic.common.Notification;
import com.lsb.listProjectBackend.mapper.common.NotificationMapper;
import com.lsb.listProjectBackend.repository.dynamic.common.NotificationRepository;
import com.lsb.listProjectBackend.service.stream.EventStreamService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@UseDynamic
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {
    private final NotificationRepository notificationRepository;
    private final NotificationMapper notificationMapper;
    private final EventStreamService eventStreamService;

    @Override
    public List<NotificationTO> getAll() {
        return notificationMapper.toDomainList(notificationRepository.findLatest(Global.NOTIFICATION_LIST_LIMIT));
    }

    @Override
    public long getUnreadCount() {
        return notificationRepository.countUnread();
    }

    @Override
    public NotificationTO notify(NotificationCreateTO event) {
        Notification existing = event.dedupKey() == null ? null
                : notificationRepository.findByDedupKey(event.dedupKey()).orElse(null);
        Notification notification = existing == null ? newNotification(event) : recur(existing, event);
        NotificationTO saved = notificationMapper.toDomain(notificationRepository.save(notification));
        eventStreamService.publishNotifications(List.of(saved));
        return saved;
    }

    @Override
    @UseDynamicTx
    public void read(List<String> notificationIds) {
        if (Utils.isEmpty(notificationIds)) {
            return;
        }
        notificationRepository.markRead(notificationIds.stream().distinct().toList(), LocalDateTime.now());
    }

    @Override
    @UseDynamicTx
    public void readAll(Instant before) {
        LocalDateTime limit = before == null ? LocalDateTime.now() : LocalDateTime.ofInstant(before, ZoneOffset.UTC);
        List<String> ids = notificationRepository.findUnread().stream()
                .filter(notification -> !notification.getUpdatedTime().isAfter(limit))
                .map(Notification::getNotificationId)
                .toList();
        if (!ids.isEmpty()) {
            notificationRepository.markRead(ids, LocalDateTime.now());
        }
    }

    private Notification newNotification(NotificationCreateTO event) {
        Notification notification = notificationMapper.toEntity(event);
        notification.setNotificationId(UUID.randomUUID().toString());
        notification.setSeverity(event.severity() == null ? Global.NotificationSeverity.INFO : event.severity());
        notification.setParams(event.params() == null ? Map.of() : event.params());
        notification.setOccurrenceCount(1);
        return notification;
    }

    /** 再次發生：累加次數、改回未讀，內容以這次為準。 */
    private Notification recur(Notification notification, NotificationCreateTO event) {
        notification.setSeverity(event.severity() == null ? Global.NotificationSeverity.INFO : event.severity());
        notification.setMessage(event.message());
        notification.setParams(event.params() == null ? Map.of() : event.params());
        notification.setOccurrenceCount(notification.getOccurrenceCount() + 1);
        notification.setReadTime(null);
        return notification;
    }
}
