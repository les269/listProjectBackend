package com.lsb.listProjectBackend.service.stream;

import com.lsb.listProjectBackend.domain.common.NotificationTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * 全站共用的事件串流（/api/notification/stream）：量少、每個頁面都需要的事件。
 * 量大或只有單一頁面需要的內容另開串流，例如 {@link ConsoleLogStreamService}。
 */
@Service
public class EventStreamService {
    private final SseBroadcaster sseBroadcaster = new SseBroadcaster("event");

    public SseEmitter subscribe() {
        return sseBroadcaster.subscribe();
    }

    /** 推送事件名稱為 notification，內容為本次新增或更新的通知。 */
    public void publishNotifications(List<NotificationTO> notifications) {
        if (!notifications.isEmpty()) {
            sseBroadcaster.send(SseEmitter.event().name("notification").data(notifications));
        }
    }

    /** 推送事件名稱為 spider-job，內容為目前所有進行中（QUEUED / RUNNING）的爬蟲任務完整清單，空清單也會推送。 */
    public void publishSpiderJobs(List<SpiderJobTO> activeJobs) {
        sseBroadcaster.send(SseEmitter.event().name("spider-job").data(activeJobs));
    }

    @PreDestroy
    public void shutdown() {
        sseBroadcaster.shutdown();
    }
}
