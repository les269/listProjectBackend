package com.lsb.listProjectBackend.controller.common;

import com.lsb.listProjectBackend.domain.common.NotificationTO;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.service.common.NotificationStreamService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/notification")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService notificationService;
    private final NotificationStreamService notificationStreamService;

    @GetMapping("/all")
    public List<NotificationTO> getAll() {
        return notificationService.getAll();
    }

    @GetMapping("/unread-count")
    public long getUnreadCount() {
        return notificationService.getUnreadCount();
    }

    @PostMapping("/read")
    public void read(@RequestBody List<String> notificationIds) {
        notificationService.read(notificationIds);
    }

    /** before 為前端畫面上最新一筆的 updatedTime，避免把使用者還沒看到的通知標成已讀。 */
    @PostMapping("/read-all")
    public void readAll(@RequestParam(value = "before", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime before) {
        notificationService.readAll(before);
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return notificationStreamService.subscribe();
    }
}
