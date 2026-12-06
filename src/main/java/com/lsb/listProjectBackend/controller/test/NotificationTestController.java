package com.lsb.listProjectBackend.controller.test;

import com.lsb.listProjectBackend.domain.common.NotificationTO;
import com.lsb.listProjectBackend.domain.spider.ChallengeRequiredException;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 測試用：不必真的被網站擋下，就能產生通知並觸發 SSE 推播。prod profile 不載入。 */
@Profile("!prod")
@CrossOrigin("*")
@RestController
@RequestMapping("/api/test")
@RequiredArgsConstructor
public class NotificationTestController {
    private final NotificationService notificationService;

    /**
     * 產生一筆 CHALLENGE_REQUIRED 通知，與爬蟲被擋時的內容相同。
     * 同一個 host 重複呼叫會累加次數並改回未讀，可用來測試合併行為。
     */
    @PostMapping("/notification")
    public NotificationTO createChallengeNotification(
            @RequestParam(value = "host", defaultValue = "example.com") String host,
            @RequestParam(value = "url", required = false) String url) {
        String targetUrl = Utils.isBlank(url) ? "https://" + host + "/" : url;
        return notificationService.notify(new ChallengeRequiredException(host, targetUrl).toNotification());
    }
}
