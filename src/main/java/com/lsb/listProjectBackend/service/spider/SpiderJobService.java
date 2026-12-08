package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderJobRequest;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;

import java.util.List;

/**
 * 爬蟲背景任務：檢查互斥、寫入 spider_job、交給背景執行緒執行，並透過 SSE 推送進行中的任務清單。
 * 資料存在 local DB。
 */
public interface SpiderJobService {

    /**
     * 整批送出：任何一個任務的鎖與進行中任務有交集時整批拒絕（409），否則全部以 QUEUED 寫入後交給背景執行。
     *
     * @return 依 requests 順序回傳已建立的任務
     */
    List<SpiderJobTO> submit(List<SpiderJobRequest> requests);

    /** 進行中（QUEUED / RUNNING）的任務，依建立時間排序；超過心跳期限的任務會先標為 FAILED 而不列出。 */
    List<SpiderJobTO> getActive();

    /** 最近的任務（含已結束），依建立時間由新到舊。 */
    List<SpiderJobTO> getLatest(Integer limit);

    /**
     * 手動把進行中的任務標為 FAILED 並釋放鎖，用於任務卡住時解鎖。
     * 只改狀態，不會停止仍在執行的程式：排隊中的不再執行，執行中的跑完後結果不覆蓋 FAILED。
     * 任務不存在回傳 404，已結束回傳 400。
     */
    SpiderJobTO fail(String jobId);

    /** 任一鎖被進行中任務佔用時拋出 409；只檢查不佔鎖，給同步執行的動作使用。 */
    void checkNotLocked(List<String> lockKeys);

    /** 沒有進行中任務時才執行 action，否則拋出 409；執行期間不接受新任務。給切換資料庫等動作使用。 */
    void runWhenIdle(Runnable action);
}
