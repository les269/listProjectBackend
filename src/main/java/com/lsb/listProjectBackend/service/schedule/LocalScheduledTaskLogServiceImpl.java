package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskLogTO;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTaskLog;
import com.lsb.listProjectBackend.mapper.schedule.LocalScheduledTaskMapper;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskLogRepository;
import com.lsb.listProjectBackend.utils.Global;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 本機排程任務執行紀錄。資料存在 local DB，不需要 @UseDynamic。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocalScheduledTaskLogServiceImpl implements LocalScheduledTaskLogService {
    private static final int MESSAGE_MAX_LENGTH = 2000;

    private final LocalScheduledTaskLogRepository logRepository;
    private final LocalScheduledTaskMapper mapper;

    @Override
    public List<LocalScheduledTaskLogTO> getLatest(String taskId, int limit) {
        return mapper.toLogDomainList(logRepository.findLatestByTaskId(taskId, limit));
    }

    @Override
    public void save(LocalScheduledTaskLog runLog) {
        String message = runLog.getMessage();
        if (message != null && message.length() > MESSAGE_MAX_LENGTH) {
            runLog.setMessage(message.substring(0, MESSAGE_MAX_LENGTH));
        }
        // 寫入失敗只記 log，不往外拋，避免影響任務執行
        try {
            logRepository.save(runLog);
            logRepository.deleteOverflow(runLog.getTaskId(), Global.LOCAL_SCHEDULED_TASK_LOG_KEEP);
        } catch (RuntimeException e) {
            log.error("寫入排程任務 {} 的執行紀錄失敗", runLog.getTaskId(), e);
        }
    }

    @Override
    public void deleteByTaskId(String taskId) {
        logRepository.deleteByTaskId(taskId);
    }

    @Override
    public void markRunningAsFailed(String message) {
        logRepository.markRunningAsFailed(LocalDateTime.now(), message);
    }
}
