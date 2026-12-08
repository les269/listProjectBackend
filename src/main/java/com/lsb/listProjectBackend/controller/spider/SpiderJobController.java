package com.lsb.listProjectBackend.controller.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 爬蟲背景任務查詢。進行中清單的即時變化由 /api/notification/stream 的 spider-job 事件推送。 */
@CrossOrigin("*")
@RestController
@RequestMapping("/api/spider-job")
@RequiredArgsConstructor
public class SpiderJobController {
    private final SpiderJobService spiderJobService;

    /** 進行中（QUEUED / RUNNING）的任務，供前端初次載入或 SSE 重連後同步狀態。 */
    @GetMapping("/active")
    public List<SpiderJobTO> getActive() {
        return spiderJobService.getActive();
    }

    /** 最近的任務（含已結束），依建立時間由新到舊，預設 50 筆、最多 200 筆。 */
    @GetMapping("/latest")
    public List<SpiderJobTO> getLatest(@RequestParam(value = "limit", required = false) Integer limit) {
        return spiderJobService.getLatest(limit);
    }

    /**
     * 手動把卡住的任務標為 FAILED 並釋放鎖；不會停止仍在執行的程式。
     * 任務不存在回傳 404，已結束回傳 400。
     */
    @PostMapping("/fail")
    public SpiderJobTO fail(@RequestParam("jobId") String jobId) {
        return spiderJobService.fail(jobId);
    }
}
