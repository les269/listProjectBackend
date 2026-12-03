package com.lsb.listProjectBackend.service.schedule.handler;

import com.lsb.listProjectBackend.utils.Global;

/** handler 執行結果，只允許 SUCCESS 或 SKIPPED；失敗請直接拋出例外。 */
public record LocalScheduledTaskResult(Global.ScheduledTaskStatus status, String message) {

    public static LocalScheduledTaskResult success(String message) {
        return new LocalScheduledTaskResult(Global.ScheduledTaskStatus.SUCCESS, message);
    }

    public static LocalScheduledTaskResult skipped(String message) {
        return new LocalScheduledTaskResult(Global.ScheduledTaskStatus.SKIPPED, message);
    }
}
