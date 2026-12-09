package com.lsb.listProjectBackend.service.stream;

import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/** 主控台 log 專用串流（/api/console-log/stream）：量大且只有主控台頁需要，只在該頁開啟時連線。 */
@Service
public class ConsoleLogStreamService {
    private final SseBroadcaster sseBroadcaster = new SseBroadcaster("console-log");

    public SseEmitter subscribe() {
        return sseBroadcaster.subscribe();
    }

    public boolean hasSubscribers() {
        return sseBroadcaster.hasSubscribers();
    }

    /** 推送事件名稱為 console-log，內容為上次推送後新增的主控台 log（依 seq 遞增）。 */
    public void publish(List<ConsoleLogTO> consoleLogs) {
        if (!consoleLogs.isEmpty()) {
            sseBroadcaster.send(SseEmitter.event().name("console-log").data(consoleLogs));
        }
    }

    @PreDestroy
    public void shutdown() {
        sseBroadcaster.shutdown();
    }
}
