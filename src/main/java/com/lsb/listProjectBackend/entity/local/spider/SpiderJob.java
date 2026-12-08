package com.lsb.listProjectBackend.entity.local.spider;

import com.lsb.listProjectBackend.utils.Global;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/** 爬蟲背景任務（local DB）。lockKeys、params 以 JSON 字串儲存，由 mapper 轉換。 */
@Data
@Entity
@Table(name = "spider_job")
public class SpiderJob implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "job_id")
    private String jobId;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_type", nullable = false)
    private Global.SpiderJobType jobType;

    @Column(name = "description")
    private String description;

    @Column(name = "lock_keys", nullable = false)
    private String lockKeys;

    @Column(name = "database_key")
    private String databaseKey;

    @Column(name = "instance_key", nullable = false)
    private String instanceKey;

    @Column(name = "params")
    private String params;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Global.SpiderJobStatus status;

    @Column(name = "message")
    private String message;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;

    @Column(name = "start_time")
    private LocalDateTime startTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    /** 執行中的程序定期更新；只供後端判斷程序是否還活著，不回傳前端。 */
    @Column(name = "heartbeat_time")
    private LocalDateTime heartbeatTime;
}
