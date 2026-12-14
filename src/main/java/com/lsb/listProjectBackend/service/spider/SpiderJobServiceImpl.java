package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.domain.spider.SpiderJobRequest;
import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.entity.local.Setting;
import com.lsb.listProjectBackend.entity.local.spider.SpiderJob;
import com.lsb.listProjectBackend.mapper.spider.SpiderJobMapper;
import com.lsb.listProjectBackend.repository.local.common.SettingRepository;
import com.lsb.listProjectBackend.repository.local.spider.SpiderJobRepository;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.service.stream.EventStreamService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 爬蟲背景任務。資料存在 local DB，不需要 @UseDynamic；任務內容呼叫的 service 會各自切換 dynamic DB。
 * <p>
 * 送出任務與 {@link #runWhenIdle} 都是 synchronized，確保「檢查鎖 → 寫入」之間不會被其他送出或切換資料庫插隊。
 * 正式區與測試區共用 local DB，因此衝突檢查會看到其他程序的任務；但 synchronized 只在單一程序內有效。
 * <p>
 * 程序被直接終止（例如 schtasks /end）時任務會停在進行中。執行中的程序每
 * {@link Global#SPIDER_JOB_HEARTBEAT_SECONDS} 秒更新自己任務的 heartbeat_time；讀取進行中任務時，
 * 超過 {@link Global#SPIDER_JOB_STALE_SECONDS} 秒沒有心跳的視為程序已終止，標為 FAILED 並釋放鎖。
 */
@Slf4j
@Service
public class SpiderJobServiceImpl implements SpiderJobService, DisposableBean {
    static final String INTERRUPTED_MESSAGE = "應用程式重啟，任務中斷";
    static final String STALE_MESSAGE = "執行任務的程序已停止回應，任務中斷";
    static final String MANUAL_FAILED_MESSAGE = "手動標記為失敗";
    private static final int MESSAGE_MAX_LENGTH = 2000;
    private static final int DEFAULT_LATEST_LIMIT = 50;
    private static final int MAX_LATEST_LIMIT = 200;

    private final SpiderJobRepository spiderJobRepository;
    private final SettingRepository settingRepository;
    private final NotificationService notificationService;
    private final EventStreamService eventStreamService;
    private final SpiderJobMapper spiderJobMapper;
    private final Executor executor;
    private final ScheduledExecutorService heartbeatScheduler;
    private final String instanceKey;

    @Autowired
    public SpiderJobServiceImpl(SpiderJobRepository spiderJobRepository, SettingRepository settingRepository,
            NotificationService notificationService, EventStreamService eventStreamService,
            SpiderJobMapper spiderJobMapper, @Value("${server.port:8080}") String instanceKey) {
        this(spiderJobRepository, settingRepository, notificationService, eventStreamService,
                spiderJobMapper, createExecutor(), Executors.newSingleThreadScheduledExecutor(runnable -> {
                    Thread thread = new Thread(runnable, "spider-job-heartbeat");
                    thread.setDaemon(true);
                    return thread;
                }), instanceKey);
    }

    SpiderJobServiceImpl(SpiderJobRepository spiderJobRepository, SettingRepository settingRepository,
            NotificationService notificationService, EventStreamService eventStreamService,
            SpiderJobMapper spiderJobMapper, Executor executor, ScheduledExecutorService heartbeatScheduler,
            String instanceKey) {
        this.spiderJobRepository = spiderJobRepository;
        this.settingRepository = settingRepository;
        this.notificationService = notificationService;
        this.eventStreamService = eventStreamService;
        this.spiderJobMapper = spiderJobMapper;
        this.executor = executor;
        this.heartbeatScheduler = heartbeatScheduler;
        this.instanceKey = instanceKey;
    }

    /** 內部自建，不註冊為 Spring bean，以免取代 Spring Boot 自動設定的 applicationTaskExecutor。 */
    private static ThreadPoolTaskExecutor createExecutor() {
        ThreadPoolTaskExecutor threadPoolTaskExecutor = new ThreadPoolTaskExecutor();
        threadPoolTaskExecutor.setCorePoolSize(Global.SPIDER_JOB_POOL_SIZE);
        threadPoolTaskExecutor.setMaxPoolSize(Global.SPIDER_JOB_POOL_SIZE);
        threadPoolTaskExecutor.setThreadNamePrefix("spider-job-");
        threadPoolTaskExecutor.setWaitForTasksToCompleteOnShutdown(false);
        threadPoolTaskExecutor.initialize();
        return threadPoolTaskExecutor;
    }

    // ===== 介面實作 =====

    @Override
    public synchronized List<SpiderJobTO> submit(List<SpiderJobRequest> requests) {
        if (Utils.isEmpty(requests)) {
            return List.of();
        }
        throwIfBatchConflict(requests);
        Set<String> requestedLockKeys = requests.stream()
                .flatMap(request -> request.lockKeys().stream())
                .collect(Collectors.toSet());
        throwIfLocked(getActive(), requestedLockKeys);

        String databaseKey = settingRepository.findById(Global.CURRENT_DYNAMIC_DB_SETTING_NAME)
                .map(Setting::getValue)
                .filter(Utils::isNotBlank)
                .orElse(Global.DEFAULT_DYNAMIC_DB_KEY);
        LocalDateTime now = LocalDateTime.now();
        List<SpiderJob> pendingJobs = requests.stream().map(request -> {
            SpiderJob job = spiderJobMapper.toEntity(new SpiderJobTO(UUID.randomUUID().toString(),
                    request.jobType(), request.description(), request.lockKeys(), databaseKey, request.params(),
                    Global.SpiderJobStatus.QUEUED, null, null, null, null));
            job.setCreateTime(now);
            job.setInstanceKey(instanceKey);
            job.setHeartbeatTime(now);
            return job;
        }).toList();
        List<SpiderJobTO> savedJobs = spiderJobMapper.toDomainList(spiderJobRepository.saveAll(pendingJobs));
        deleteExpired();
        eventStreamService.publishSpiderJobs(getActive());

        IntStream.range(0, savedJobs.size()).forEach(index -> {
            SpiderJobTO job = savedJobs.get(index);
            SpiderJobTask task = requests.get(index).task();
            executor.execute(() -> run(job, task));
        });
        return savedJobs;
    }

    /** 超過心跳期限的任務在這裡標為 FAILED，不出現在回傳中；所有衝突檢查都經過這裡。 */
    @Override
    public List<SpiderJobTO> getActive() {
        List<SpiderJob> activeJobs = spiderJobRepository.findActive();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusSeconds(Global.SPIDER_JOB_STALE_SECONDS);
        Set<String> staleJobIds = activeJobs.stream()
                .filter(job -> (job.getHeartbeatTime() != null ? job.getHeartbeatTime() : job.getCreateTime())
                        .isBefore(staleBefore))
                .map(SpiderJob::getJobId)
                .collect(Collectors.toSet());
        if (staleJobIds.isEmpty()) {
            return spiderJobMapper.toDomainList(activeJobs);
        }
        log.warn("爬蟲任務 {} 超過 {} 秒沒有心跳，標為 FAILED", staleJobIds, Global.SPIDER_JOB_STALE_SECONDS);
        spiderJobRepository.markFailed(List.copyOf(staleJobIds), STALE_MESSAGE, now);
        return spiderJobMapper.toDomainList(activeJobs.stream()
                .filter(job -> !staleJobIds.contains(job.getJobId()))
                .toList());
    }

    @Override
    public List<SpiderJobTO> getLatest(Integer limit) {
        int size = limit == null || limit < 1 ? DEFAULT_LATEST_LIMIT : Math.min(limit, MAX_LATEST_LIMIT);
        return spiderJobMapper.toDomainList(spiderJobRepository.findLatest(size));
    }

    @Override
    public void checkNotLocked(List<String> lockKeys) {
        throwIfLocked(getActive(), new HashSet<>(lockKeys));
    }

    @Override
    public synchronized SpiderJobTO fail(String jobId) {
        SpiderJob job = spiderJobRepository.findById(Utils.isBlank(jobId) ? "" : jobId)
                .orElseThrow(() -> new LsbException(ErrorCode.SPIDER_JOB_NOT_FOUND, "jobId", jobId));
        if (job.getStatus() != Global.SpiderJobStatus.QUEUED && job.getStatus() != Global.SpiderJobStatus.RUNNING) {
            // description 可能為 null，Map.of 不接受
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("jobId", jobId);
            args.put("description", job.getDescription());
            throw new LsbException(ErrorCode.SPIDER_JOB_ALREADY_FINISHED, args);
        }
        log.warn("手動把爬蟲任務 {} ({}) 標為 FAILED", jobId, job.getDescription());
        spiderJobRepository.markFailed(List.of(jobId), MANUAL_FAILED_MESSAGE, LocalDateTime.now());
        eventStreamService.publishSpiderJobs(getActive());
        return spiderJobRepository.findById(jobId).map(spiderJobMapper::toDomain).orElse(null);
    }

    @Override
    public synchronized void runWhenIdle(Runnable action) {
        List<SpiderJobTO> activeJobs = getActive();
        if (!activeJobs.isEmpty()) {
            throw new LsbException(ErrorCode.SPIDER_JOB_ACTIVE, Map.of("count", activeJobs.size(),
                    "jobs", activeJobs.stream().map(SpiderJobTO::description).toList()));
        }
        action.run();
    }

    // ===== 啟動與執行 =====

    /** 把這個程序上次中斷而殘留的任務標為 FAILED、刪除過期的紀錄，並開始定期更新心跳。 */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            spiderJobRepository.markInstanceActiveAsFailed(instanceKey, INTERRUPTED_MESSAGE, LocalDateTime.now());
            deleteExpired();
        } catch (RuntimeException e) {
            log.error("清理爬蟲背景任務失敗", e);
        }
        heartbeatScheduler.scheduleAtFixedRate(() -> {
            try {
                spiderJobRepository.heartbeat(instanceKey, LocalDateTime.now());
            } catch (RuntimeException e) {
                log.error("更新爬蟲任務心跳失敗", e);
            }
        }, Global.SPIDER_JOB_HEARTBEAT_SECONDS, Global.SPIDER_JOB_HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * 在背景執行緒執行任務；任何例外都轉成 FAILED，不會往外拋。
     * 排隊期間已被標為失敗的任務不執行；執行期間被標為失敗的任務，結果不覆蓋 FAILED，也不發結束通知。
     */
    void run(SpiderJobTO job, SpiderJobTask task) {
        Global.SpiderJobStatus status;
        String message;
        try {
            if (spiderJobRepository.markRunning(job.jobId(), LocalDateTime.now()) == 0) {
                log.info("爬蟲任務 {} ({}) 已不在排隊中，不執行", job.jobId(), job.description());
                return;
            }
            eventStreamService.publishSpiderJobs(getActive());
            message = task.run();
            status = Global.SpiderJobStatus.SUCCESS;
        } catch (Throwable e) {
            log.error("爬蟲任務 {} ({}) 執行失敗", job.jobId(), job.description(), e);
            // 業務例外（例如遇到驗證頁）的訊息本身就是給使用者看的，不加類別名稱
            if (e instanceof LsbException && Utils.isNotBlank(e.getMessage())) {
                message = e.getMessage();
            } else {
                message = Utils.isBlank(e.getMessage()) ? e.getClass().getSimpleName()
                        : e.getClass().getSimpleName() + ": " + e.getMessage();
            }
            status = Global.SpiderJobStatus.FAILED;
        }
        if (message != null && message.length() > MESSAGE_MAX_LENGTH) {
            message = message.substring(0, MESSAGE_MAX_LENGTH);
        }
        int updated;
        try {
            updated = spiderJobRepository.finish(job.jobId(), status.name(), message, LocalDateTime.now());
            eventStreamService.publishSpiderJobs(getActive());
        } catch (RuntimeException e) {
            log.error("更新爬蟲任務 {} 的結束狀態失敗", job.jobId(), e);
            return;
        }
        if (updated == 0) {
            log.info("爬蟲任務 {} ({}) 執行期間已被標為失敗，不更新結果: {} {}", job.jobId(), job.description(),
                    status, message);
            return;
        }
        notifyFinished(job, status, message);
    }

    @Override
    public void destroy() {
        heartbeatScheduler.shutdownNow();
        if (executor instanceof ThreadPoolTaskExecutor threadPoolTaskExecutor) {
            threadPoolTaskExecutor.shutdown();
        }
    }

    // ===== 輔助方法 =====

    private static void throwIfLocked(List<SpiderJobTO> activeJobs, Set<String> lockKeys) {
        List<SpiderJobTO> conflictJobs = activeJobs.stream()
                .filter(job -> job.lockKeys().stream().anyMatch(lockKeys::contains))
                .toList();
        if (!conflictJobs.isEmpty()) {
            throw new LsbException(ErrorCode.SPIDER_JOB_CONFLICT,
                    "jobs", conflictJobs.stream().map(SpiderJobTO::description).toList());
        }
    }

    /** 同一批的任務會同時執行，彼此的鎖不能重複，例如兩個 dataset 共用同一份分頁爬蟲。 */
    private static void throwIfBatchConflict(List<SpiderJobRequest> requests) {
        Map<String, List<String>> descriptionsByLockKey = new LinkedHashMap<>();
        for (SpiderJobRequest request : requests) {
            for (String lockKey : new LinkedHashSet<>(request.lockKeys())) {
                descriptionsByLockKey.computeIfAbsent(lockKey, key -> new ArrayList<>()).add(request.description());
            }
        }
        List<String> conflictDescriptions = descriptionsByLockKey.values().stream()
                .filter(descriptions -> descriptions.size() > 1)
                .flatMap(List::stream)
                .distinct()
                .toList();
        if (!conflictDescriptions.isEmpty()) {
            throw new LsbException(ErrorCode.SPIDER_JOB_BATCH_CONFLICT, "jobs", conflictDescriptions);
        }
    }

    /** 刪除超過保留天數的已結束任務；在記憶體比對時間，避免依賴 SQLite 的日期儲存格式。 */
    private void deleteExpired() {
        LocalDateTime expireTime = LocalDateTime.now().minusDays(Global.SPIDER_JOB_KEEP_DAYS);
        List<String> expiredJobIds = spiderJobRepository.findFinished().stream()
                .filter(job -> job.getCreateTime() == null || job.getCreateTime().isBefore(expireTime))
                .map(SpiderJob::getJobId)
                .toList();
        if (!expiredJobIds.isEmpty()) {
            spiderJobRepository.deleteAllByIdInBatch(expiredJobIds);
        }
    }

    /** 寫入通知失敗只記 log，不影響任務狀態。 */
    private void notifyFinished(SpiderJobTO job, Global.SpiderJobStatus status, String message) {
        boolean success = status == Global.SpiderJobStatus.SUCCESS;
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("jobId", job.jobId());
        params.put("jobType", job.jobType().name());
        params.put("status", status.name());
        if (job.params() != null) {
            params.putAll(job.params());
        }
        String text = job.description() + (success ? " 完成" : " 失敗")
                + (Utils.isBlank(message) ? "" : "：" + message);
        try {
            notificationService.notify(new NotificationCreateTO(Global.NotificationType.SPIDER_JOB_FINISHED,
                    success ? Global.NotificationSeverity.INFO : Global.NotificationSeverity.ERROR, text, params,
                    null));
        } catch (RuntimeException e) {
            log.error("寫入爬蟲任務 {} 的結束通知失敗", job.jobId(), e);
        }
    }
}
