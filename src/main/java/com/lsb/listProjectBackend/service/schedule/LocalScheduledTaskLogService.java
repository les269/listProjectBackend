package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskLogTO;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTaskLog;

import java.util.List;

public interface LocalScheduledTaskLogService {
    /** 依 log_id 由新到舊取得指定任務最新 limit 筆紀錄。 */
    List<LocalScheduledTaskLogTO> getLatest(String taskId, int limit);

    /**
     * 執行紀錄的唯一寫入點：截斷訊息、寫入、清除超過保留數量的舊紀錄。
     * 新紀錄寫入後會回填 logId，呼叫端可沿用同一個物件再次儲存以更新狀態。
     * 寫入失敗只記 log，不會丟出例外。
     */
    void save(LocalScheduledTaskLog runLog);

    void deleteByTaskId(String taskId);

    /** 應用程式重啟後，把上次中斷而殘留 RUNNING 的紀錄標為 FAILED。 */
    void markRunningAsFailed(String message);
}
