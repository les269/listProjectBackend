package com.lsb.listProjectBackend.controller.common;

import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;
import com.lsb.listProjectBackend.service.common.ConsoleLogService;
import com.lsb.listProjectBackend.service.stream.ConsoleLogStreamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/** 主控台 log：recent 供開頁與重連時補抓，stream 為只有主控台頁使用的 SSE。 */
@CrossOrigin("*")
@RestController
@RequestMapping("/api/console-log")
@RequiredArgsConstructor
public class ConsoleLogController {
    private final ConsoleLogService consoleLogService;
    private final ConsoleLogStreamService consoleLogStreamService;

    @GetMapping("/recent")
    public List<ConsoleLogTO> getRecent(@RequestParam(value = "afterSeq", required = false) Long afterSeq) {
        return consoleLogService.getRecent(afterSeq);
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return consoleLogStreamService.subscribe();
    }
}
