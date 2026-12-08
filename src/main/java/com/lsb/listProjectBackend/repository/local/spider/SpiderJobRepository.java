package com.lsb.listProjectBackend.repository.local.spider;

import com.lsb.listProjectBackend.entity.local.spider.SpiderJob;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

public interface SpiderJobRepository extends JpaRepository<SpiderJob, String> {

    @Query(value = "SELECT * FROM spider_job WHERE status IN ('QUEUED', 'RUNNING') ORDER BY create_time, job_id",
            nativeQuery = true)
    List<SpiderJob> findActive();

    @Query(value = "SELECT * FROM spider_job WHERE status IN ('SUCCESS', 'FAILED')", nativeQuery = true)
    List<SpiderJob> findFinished();

    @Query(value = "SELECT * FROM spider_job ORDER BY create_time DESC, job_id LIMIT :limit", nativeQuery = true)
    List<SpiderJob> findLatest(@Param("limit") int limit);

    /** 只有仍在排隊的任務會開始；已被標為失敗的回傳 0，呼叫端不再執行。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE spider_job SET status = 'RUNNING', start_time = :startTime, heartbeat_time = :startTime "
            + "WHERE job_id = :jobId AND status = 'QUEUED'", nativeQuery = true)
    int markRunning(@Param("jobId") String jobId, @Param("startTime") LocalDateTime startTime);

    /** 只更新仍在進行中的任務；執行期間已被標為失敗的回傳 0，不覆蓋。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE spider_job SET status = :status, message = :message, end_time = :endTime "
            + "WHERE job_id = :jobId AND status IN ('QUEUED', 'RUNNING')", nativeQuery = true)
    int finish(@Param("jobId") String jobId, @Param("status") String status, @Param("message") String message,
            @Param("endTime") LocalDateTime endTime);

    /** 更新這個程序所有進行中任務的心跳時間。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE spider_job SET heartbeat_time = :heartbeatTime "
            + "WHERE instance_key = :instanceKey AND status IN ('QUEUED', 'RUNNING')", nativeQuery = true)
    int heartbeat(@Param("instanceKey") String instanceKey, @Param("heartbeatTime") LocalDateTime heartbeatTime);

    /** 把指定的進行中任務標為 FAILED；已結束的不受影響。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE spider_job SET status = 'FAILED', message = :message, end_time = :endTime "
            + "WHERE job_id IN (:jobIds) AND status IN ('QUEUED', 'RUNNING')", nativeQuery = true)
    int markFailed(@Param("jobIds") List<String> jobIds, @Param("message") String message,
            @Param("endTime") LocalDateTime endTime);

    /** 應用程式重啟後，把這個程序上次殘留的 QUEUED / RUNNING 任務標為 FAILED。 */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE spider_job SET status = 'FAILED', message = :message, end_time = :endTime "
            + "WHERE instance_key = :instanceKey AND status IN ('QUEUED', 'RUNNING')", nativeQuery = true)
    int markInstanceActiveAsFailed(@Param("instanceKey") String instanceKey, @Param("message") String message,
            @Param("endTime") LocalDateTime endTime);
}
