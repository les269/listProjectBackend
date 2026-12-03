package com.lsb.listProjectBackend.entity.local.schedule;

import com.lsb.listProjectBackend.utils.Global;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/** 本機排程任務設定（local DB）。 */
@Data
@Entity
@Table(name = "local_scheduled_task")
public class LocalScheduledTask implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "task_id")
    private String taskId;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", nullable = false)
    private Global.LocalScheduledTaskType taskType;

    @Column(name = "target_id")
    private String targetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "schedule_type", nullable = false)
    private Global.ScheduleType scheduleType;

    /** ONCE 為延遲量，INTERVAL 為間隔量。 */
    @Column(name = "interval_value")
    private Long intervalValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "interval_unit")
    private Global.TimeUnit intervalUnit;

    /** 第一次執行時間，為 timeZone 的當地時間。 */
    @Column(name = "start_time")
    private LocalDateTime startTime;

    @Column(name = "force_run_on_startup", nullable = false)
    private Integer forceRunOnStartup = 0;

    /** 空值使用伺服器時區。 */
    @Enumerated(EnumType.STRING)
    @Column(name = "time_zone")
    private Global.Timezones timeZone;

    /** 任務參數 JSON 字串，由 mapper 轉為 Map。 */
    @Column(name = "params")
    private String params;

    @Column(name = "enabled", nullable = false)
    private Integer enabled = 1;

    @Column(name = "description")
    private String description;

    @Column(name = "last_run_time")
    private LocalDateTime lastRunTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "last_status")
    private Global.ScheduledTaskStatus lastStatus;

    @Column(name = "last_message")
    private String lastMessage;

    @CreationTimestamp
    @Column(name = "created_time", updatable = false)
    private LocalDateTime createdTime;

    @UpdateTimestamp
    @Column(name = "updated_time", nullable = false)
    private LocalDateTime updatedTime;
}
