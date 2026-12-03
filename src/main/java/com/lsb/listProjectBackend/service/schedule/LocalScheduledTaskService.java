package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskLogTO;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewReqTO;
import com.lsb.listProjectBackend.domain.schedule.LocalSchedulePreviewTO;
import com.lsb.listProjectBackend.utils.Global;

import java.util.List;

public interface LocalScheduledTaskService {
    List<LocalScheduledTaskTO> getAll();

    LocalScheduledTaskTO getById(String taskId);

    /** 功能頁用：查詢某個目標的排程。targetId 可為空（例如 DISK_REFRESH）。 */
    List<LocalScheduledTaskTO> getByTarget(Global.LocalScheduledTaskType taskType, String targetId);

    /** 新增或修改，儲存後立即重新排程。 */
    LocalScheduledTaskTO update(LocalScheduledTaskTO to);

    void delete(String taskId);

    /** 非同步立即手動執行一次，停用中的任務也可執行。 */
    void run(String taskId);

    List<LocalScheduledTaskLogTO> getLogs(String taskId, Integer limit);

    /** 驗證排程設定並回傳說明與接下來的執行時間。 */
    LocalSchedulePreviewTO previewSchedule(LocalSchedulePreviewReqTO req);
}
