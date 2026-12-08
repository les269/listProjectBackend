package com.lsb.listProjectBackend.domain.spider;

import com.lsb.listProjectBackend.service.spider.SpiderJobTask;
import com.lsb.listProjectBackend.utils.Global;

import java.util.List;
import java.util.Map;

/**
 * 送出爬蟲背景任務的內容。
 *
 * @param lockKeys 任務執行期間佔用的鎖，與進行中任務的鎖有交集時拒絕送出
 * @param task     背景執行的內容；呼叫 dynamic DB 的 service 時必須經過 Spring proxy，才會切換資料庫
 */
public record SpiderJobRequest(
        Global.SpiderJobType jobType,
        String description,
        List<String> lockKeys,
        Map<String, Object> params,
        SpiderJobTask task) {
}
