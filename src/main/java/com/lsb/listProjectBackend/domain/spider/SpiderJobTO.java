package com.lsb.listProjectBackend.domain.spider;

import com.lsb.listProjectBackend.utils.Global;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 爬蟲背景任務。前端以 lockKeys 判斷按鈕是否可執行：按鈕會用到的鎖出現在任何進行中任務的 lockKeys 時就不可執行。
 */
public record SpiderJobTO(
        String jobId,
        Global.SpiderJobType jobType,
        String description,
        List<String> lockKeys,
        String databaseKey,
        Map<String, Object> params,
        Global.SpiderJobStatus status,
        String message,
        LocalDateTime createTime,
        LocalDateTime startTime,
        LocalDateTime endTime) {
}
