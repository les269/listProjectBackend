package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.entity.dynamic.common.Notification;
import com.lsb.listProjectBackend.mapper.common.NotificationMapperImpl;
import com.lsb.listProjectBackend.repository.dynamic.common.NotificationRepository;
import com.lsb.listProjectBackend.service.stream.EventStreamService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationServiceImplTest {
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final EventStreamService eventStreamService = mock(EventStreamService.class);
    private final NotificationServiceImpl service = new NotificationServiceImpl(repository,
            new NotificationMapperImpl(), eventStreamService);

    @Test
    void recurrenceMergesIntoExistingNotificationAndMarksItUnread() {
        var existing = notification("old", "CHALLENGE_REQUIRED:a.test", 0, LocalDateTime.now().minusDays(1));
        existing.setReadTime(LocalDateTime.now().minusHours(1));
        when(repository.findByDedupKey("CHALLENGE_REQUIRED:a.test")).thenReturn(Optional.of(existing));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var saved = service.notify(event("CHALLENGE_REQUIRED:a.test", "latest"));

        assertEquals("old", saved.notificationId());
        assertEquals(1, saved.occurrenceCount());
        assertNull(saved.readTime());
        assertEquals("latest", saved.message());
        verify(eventStreamService).publishNotifications(List.of(saved));
    }

    @Test
    void newDedupKeyCreatesNotification() {
        when(repository.findByDedupKey(any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var saved = service.notify(event("CHALLENGE_REQUIRED:b.test", "new"));

        assertNotNull(saved.notificationId());
        assertEquals(1, saved.occurrenceCount());
        assertEquals("CHALLENGE_REQUIRED:b.test", saved.dedupKey());
    }

    @Test
    void notifyWithoutDedupKeySkipsLookup() {
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var saved = service.notify(event(null, "a"));

        verify(repository, never()).findByDedupKey(any());
        assertNull(saved.dedupKey());
        assertEquals(1, saved.occurrenceCount());
    }

    @Test
    void readAllOnlyMarksNotificationsUpdatedBeforeTheGivenTime() {
        var before = LocalDateTime.of(2026, 1, 1, 12, 0);
        when(repository.findUnread()).thenReturn(List.of(
                notification("seen", null, 1, before.minusMinutes(1)),
                notification("same", null, 1, before),
                notification("later", null, 1, before.plusSeconds(1))));

        service.readAll(before.toInstant(ZoneOffset.UTC));

        verify(repository).markRead(eq(List.of("seen", "same")), any(LocalDateTime.class));
    }

    @Test
    void readIgnoresEmptyIds() {
        service.read(List.of());

        verifyNoInteractions(repository);
    }

    private NotificationCreateTO event(String dedupKey, String message) {
        return new NotificationCreateTO(Global.NotificationType.CHALLENGE_REQUIRED,
                Global.NotificationSeverity.WARN, message, Map.of("host", "a.test"), dedupKey);
    }

    private Notification notification(String id, String dedupKey, int count, LocalDateTime updatedTime) {
        var notification = new Notification();
        notification.setNotificationId(id);
        notification.setType(Global.NotificationType.CHALLENGE_REQUIRED);
        notification.setSeverity(Global.NotificationSeverity.WARN);
        notification.setMessage("old");
        notification.setParams(Map.of());
        notification.setDedupKey(dedupKey);
        notification.setOccurrenceCount(count);
        notification.setUpdatedTime(updatedTime);
        return notification;
    }
}
