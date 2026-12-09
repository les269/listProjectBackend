package com.lsb.listProjectBackend.controller.common;

import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;
import com.lsb.listProjectBackend.service.common.ConsoleLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 即時內容透過 /api/notification/stream 的 console-log 事件推送，這裡只提供開頁與重連時補抓。 */
@CrossOrigin("*")
@RestController
@RequestMapping("/api/console-log")
@RequiredArgsConstructor
public class ConsoleLogController {
    private final ConsoleLogService consoleLogService;

    @GetMapping("/recent")
    public List<ConsoleLogTO> getRecent(@RequestParam(value = "afterSeq", required = false) Long afterSeq) {
        return consoleLogService.getRecent(afterSeq);
    }
}
