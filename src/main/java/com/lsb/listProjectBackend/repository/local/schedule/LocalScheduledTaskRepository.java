package com.lsb.listProjectBackend.repository.local.schedule;

import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LocalScheduledTaskRepository extends JpaRepository<LocalScheduledTask, String> {

    @Query(value = "SELECT * FROM local_scheduled_task ORDER BY task_type, target_id, created_time", nativeQuery = true)
    List<LocalScheduledTask> findAllOrdered();

    @Query(value = "SELECT * FROM local_scheduled_task WHERE enabled = 1", nativeQuery = true)
    List<LocalScheduledTask> findAllEnabled();

    /** 取得可執行的任務：停用中的任務只有手動執行（manual = true）時才會回傳。 */
    @Query(value = "SELECT * FROM local_scheduled_task WHERE task_id = :taskId AND (enabled = 1 OR :manual = 1)",
            nativeQuery = true)
    Optional<LocalScheduledTask> findRunnable(@Param("taskId") String taskId, @Param("manual") boolean manual);

    /** targetId 傳空字串可查詢 target_id 為 NULL 或空字串的任務（例如 DISK_REFRESH）。 */
    @Query(value = "SELECT * FROM local_scheduled_task WHERE task_type = :taskType "
            + "AND COALESCE(target_id, '') = :targetId ORDER BY created_time", nativeQuery = true)
    List<LocalScheduledTask> findByTaskTypeAndTargetId(@Param("taskType") String taskType,
            @Param("targetId") String targetId);

    /** 只更新執行狀態欄位，避免覆蓋使用者同時修改的設定。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE local_scheduled_task SET last_run_time = :lastRunTime, last_status = :lastStatus, "
            + "last_message = :lastMessage WHERE task_id = :taskId", nativeQuery = true)
    int updateRunState(@Param("taskId") String taskId, @Param("lastRunTime") LocalDateTime lastRunTime,
            @Param("lastStatus") String lastStatus, @Param("lastMessage") String lastMessage);

    /** ONCE 任務執行後停用。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE local_scheduled_task SET enabled = 0 WHERE task_id = :taskId", nativeQuery = true)
    int disableTask(@Param("taskId") String taskId);

    /** 應用程式重啟後，把上次中斷而殘留 RUNNING 的任務標為 FAILED。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE local_scheduled_task SET last_status = 'FAILED', last_message = :message "
            + "WHERE last_status = 'RUNNING'", nativeQuery = true)
    int markRunningAsFailed(@Param("message") String message);
}
