package com.lsb.listProjectBackend.service.schedule.handler;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.utils.Global;

/**
 * 本機排程任務的執行策略。每種 {@link Global.LocalScheduledTaskType} 對應一個實作，
 * 由 Spring 收集後交給 {@code LocalScheduledTaskRunner} 依類型分派。
 */
public interface LocalScheduledTaskHandler {

    Global.LocalScheduledTaskType type();

    /** 儲存前驗證 targetId 與 params，不合法時拋出 LsbException。 */
    void validate(LocalScheduledTaskTO task);

    /** 執行任務。拋出例外視為 FAILED。 */
    LocalScheduledTaskResult execute(LocalScheduledTaskTO task) throws Exception;
}
