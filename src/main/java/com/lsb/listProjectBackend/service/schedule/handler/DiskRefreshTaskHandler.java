package com.lsb.listProjectBackend.service.schedule.handler;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.service.file.DiskService;
import com.lsb.listProjectBackend.utils.Global;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 定時刷新 disk 表的容量資訊。不需要 targetId 與 params。 */
@Component
@RequiredArgsConstructor
public class DiskRefreshTaskHandler implements LocalScheduledTaskHandler {
    private final DiskService diskService;

    @Override
    public Global.LocalScheduledTaskType type() {
        return Global.LocalScheduledTaskType.DISK_REFRESH;
    }

    @Override
    public void validate(LocalScheduledTaskTO task) {
        // 無需驗證
    }

    @Override
    public LocalScheduledTaskResult execute(LocalScheduledTaskTO task) {
        diskService.refresh();
        return LocalScheduledTaskResult.success("磁碟資訊已刷新");
    }
}
