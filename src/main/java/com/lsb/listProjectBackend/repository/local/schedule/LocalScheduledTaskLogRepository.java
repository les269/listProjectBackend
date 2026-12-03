package com.lsb.listProjectBackend.repository.local.schedule;

import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTaskLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface LocalScheduledTaskLogRepository extends JpaRepository<LocalScheduledTaskLog, Long> {

    @Query(value = "SELECT * FROM local_scheduled_task_log WHERE task_id = :taskId "
            + "ORDER BY log_id DESC LIMIT :limit", nativeQuery = true)
    List<LocalScheduledTaskLog> findLatestByTaskId(@Param("taskId") String taskId, @Param("limit") int limit);

    /** 每個任務只保留最新 keep 筆紀錄。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM local_scheduled_task_log WHERE task_id = :taskId AND log_id NOT IN ("
            + "SELECT log_id FROM local_scheduled_task_log WHERE task_id = :taskId "
            + "ORDER BY log_id DESC LIMIT :keep)", nativeQuery = true)
    int deleteOverflow(@Param("taskId") String taskId, @Param("keep") int keep);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM local_scheduled_task_log WHERE task_id = :taskId", nativeQuery = true)
    int deleteByTaskId(@Param("taskId") String taskId);

    /** 應用程式重啟後，把上次中斷而殘留 RUNNING 的紀錄標為 FAILED。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE local_scheduled_task_log SET status = 'FAILED', end_time = :endTime, "
            + "message = :message WHERE status = 'RUNNING'", nativeQuery = true)
    int markRunningAsFailed(@Param("endTime") LocalDateTime endTime, @Param("message") String message);
}
