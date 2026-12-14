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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpiderJobServiceTest {
    private final SpiderJobRepository spiderJobRepository = mock(SpiderJobRepository.class);
    private final SettingRepository settingRepository = mock(SettingRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final EventStreamService eventStreamService = mock(EventStreamService.class);
    private final SpiderJobMapper spiderJobMapper = Mappers.getMapper(SpiderJobMapper.class);
    private final List<Runnable> pendingRuns = new ArrayList<>();
    private final ScheduledExecutorService heartbeatScheduler = mock(ScheduledExecutorService.class);
    private final SpiderJobServiceImpl service = new SpiderJobServiceImpl(spiderJobRepository, settingRepository,
            notificationService, eventStreamService, spiderJobMapper, pendingRuns::add, heartbeatScheduler,
            "8081");

    @BeforeEach
    void setup() {
        when(spiderJobRepository.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
        when(spiderJobRepository.markRunning(anyString(), any())).thenReturn(1);
        when(spiderJobRepository.finish(anyString(), anyString(), any(), any())).thenReturn(1);
        Setting setting = new Setting();
        setting.setName(Global.CURRENT_DYNAMIC_DB_SETTING_NAME);
        setting.setValue("db-a");
        when(settingRepository.findById(Global.CURRENT_DYNAMIC_DB_SETTING_NAME)).thenReturn(Optional.of(setting));
    }

    @Test
    @SuppressWarnings("unchecked")
    void submitSavesQueuedJobAndRunsItInBackground() {
        List<SpiderJobTO> jobs = service.submit(List.of(request("DATASET:a", () -> "done")));

        assertEquals(1, jobs.size());
        SpiderJobTO job = jobs.getFirst();
        assertEquals(Global.SpiderJobStatus.QUEUED, job.status());
        assertEquals("db-a", job.databaseKey());
        assertEquals(List.of("DATASET:a"), job.lockKeys());
        ArgumentCaptor<List<SpiderJob>> saved = ArgumentCaptor.forClass(List.class);
        verify(spiderJobRepository).saveAll(saved.capture());
        assertEquals("8081", saved.getValue().getFirst().getInstanceKey());
        assertEquals(job.createTime(), saved.getValue().getFirst().getHeartbeatTime().toInstant(ZoneOffset.UTC));
        verify(eventStreamService).publishSpiderJobs(anyList());
        // 送出時只排入背景，不在請求執行緒執行
        verify(spiderJobRepository, never()).markRunning(anyString(), any());

        pendingRuns.getFirst().run();

        verify(spiderJobRepository).markRunning(eq(job.jobId()), any(LocalDateTime.class));
        verify(spiderJobRepository).finish(eq(job.jobId()), eq("SUCCESS"), eq("done"), any(LocalDateTime.class));
        ArgumentCaptor<NotificationCreateTO> notification = ArgumentCaptor.forClass(NotificationCreateTO.class);
        verify(notificationService).notify(notification.capture());
        assertEquals(Global.NotificationType.SPIDER_JOB_FINISHED, notification.getValue().type());
        assertEquals(Global.NotificationSeverity.INFO, notification.getValue().severity());
        assertEquals("刷新資料集 a 完成：done", notification.getValue().message());
        assertEquals("a", notification.getValue().params().get("datasetName"));
    }

    @Test
    void failedTaskIsRecordedAsFailedWithErrorNotification() {
        service.submit(List.of(request("DATASET:a", () -> {
            throw new IllegalStateException("boom");
        })));

        pendingRuns.getFirst().run();

        verify(spiderJobRepository).finish(anyString(), eq("FAILED"), eq("IllegalStateException: boom"),
                any(LocalDateTime.class));
        ArgumentCaptor<NotificationCreateTO> notification = ArgumentCaptor.forClass(NotificationCreateTO.class);
        verify(notificationService).notify(notification.capture());
        assertEquals(Global.NotificationSeverity.ERROR, notification.getValue().severity());
    }

    @Test
    void jobFailedWhileQueuedIsNotExecuted() {
        AtomicBoolean ran = new AtomicBoolean();
        service.submit(List.of(request("DATASET:a", () -> {
            ran.set(true);
            return "a";
        })));
        when(spiderJobRepository.markRunning(anyString(), any())).thenReturn(0);

        pendingRuns.getFirst().run();

        assertFalse(ran.get());
        verify(spiderJobRepository, never()).finish(anyString(), anyString(), any(), any());
        verify(notificationService, never()).notify(any());
    }

    @Test
    void resultOfJobFailedWhileRunningIsNotNotified() {
        service.submit(List.of(request("DATASET:a", () -> "a")));
        when(spiderJobRepository.finish(anyString(), anyString(), any(), any())).thenReturn(0);

        pendingRuns.getFirst().run();

        verify(notificationService, never()).notify(any());
    }

    @Test
    void staleJobIsMarkedFailedAndReleasesItsLocks() {
        SpiderJob stale = activeJob("DATASET:a");
        stale.setJobId("stale");
        stale.setHeartbeatTime(LocalDateTime.now().minusSeconds(Global.SPIDER_JOB_STALE_SECONDS + 10));
        SpiderJob alive = activeJob("DATASET:b");
        alive.setJobId("alive");
        when(spiderJobRepository.findActive()).thenReturn(List.of(stale, alive));

        assertEquals(List.of("alive"), service.getActive().stream().map(SpiderJobTO::jobId).toList());
        verify(spiderJobRepository).markFailed(eq(List.of("stale")), eq(SpiderJobServiceImpl.STALE_MESSAGE),
                any(LocalDateTime.class));
        assertEquals(1, service.submit(List.of(request("DATASET:a", () -> "a"))).size());
    }

    @Test
    void jobWithoutHeartbeatUsesCreateTime() {
        SpiderJob legacy = activeJob("DATASET:a");
        legacy.setHeartbeatTime(null);
        legacy.setCreateTime(LocalDateTime.now().minusHours(1));
        when(spiderJobRepository.findActive()).thenReturn(List.of(legacy));

        assertTrue(service.getActive().isEmpty());
    }

    @Test
    void failMarksActiveJobAndPublishes() {
        SpiderJob job = activeJob("DATASET:a");
        when(spiderJobRepository.findById("active")).thenReturn(Optional.of(job));

        service.fail("active");

        verify(spiderJobRepository).markFailed(eq(List.of("active")), eq(SpiderJobServiceImpl.MANUAL_FAILED_MESSAGE),
                any(LocalDateTime.class));
        verify(eventStreamService).publishSpiderJobs(anyList());
    }

    @Test
    void failRejectsMissingOrFinishedJob() {
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(LsbException.class, () -> service.fail("missing")).getStatus());

        SpiderJob finished = finishedJob("done", LocalDateTime.now());
        when(spiderJobRepository.findById("done")).thenReturn(Optional.of(finished));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(LsbException.class, () -> service.fail("done")).getStatus());
        verify(spiderJobRepository, never()).markFailed(anyList(), anyString(), any());
    }

    @Test
    void submitIsRejectedWhenAnyLockOverlapsActiveJob() {
        when(spiderJobRepository.findActive()).thenReturn(List.of(activeJob("GROUP:g", "DATASET:a", "DATASET:b")));

        var error = assertThrows(LsbException.class, () -> service.submit(List.of(
                request("DATASET:c", () -> "c"), request("DATASET:b", () -> "b"))));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertEquals(ErrorCode.SPIDER_JOB_CONFLICT, error.getErrorCode());
        assertEquals(List.of("刷新群組 g"), error.getArgs().get("jobs"));
        assertTrue(error.getMessage().contains("刷新群組 g"));
        verify(spiderJobRepository, never()).saveAll(anyList());
        assertTrue(pendingRuns.isEmpty());
    }

    @Test
    void submitIsRejectedWhenRequestsInSameBatchShareLock() {
        var first = new SpiderJobRequest(Global.SpiderJobType.DATASET, "刷新資料集 a",
                List.of("DATASET:a", "PAGINATION:p1"), Map.of("datasetName", "a"), () -> "a");
        var second = new SpiderJobRequest(Global.SpiderJobType.DATASET, "刷新資料集 b",
                List.of("DATASET:b", "PAGINATION:p1"), Map.of("datasetName", "b"), () -> "b");

        var error = assertThrows(LsbException.class, () -> service.submit(List.of(first, second,
                request("DATASET:c", () -> "c"))));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertEquals(ErrorCode.SPIDER_JOB_BATCH_CONFLICT, error.getErrorCode());
        assertEquals(List.of("刷新資料集 a", "刷新資料集 b"), error.getArgs().get("jobs"));
        verify(spiderJobRepository, never()).saveAll(anyList());
        assertTrue(pendingRuns.isEmpty());
    }

    @Test
    void submitIsAllowedWhenLocksDoNotOverlap() {
        when(spiderJobRepository.findActive()).thenReturn(List.of(activeJob("DATASET:a")));

        assertEquals(1, service.submit(List.of(request("DATASET:b", () -> "b"))).size());
        assertEquals(1, pendingRuns.size());
    }

    @Test
    void checkNotLockedOnlyThrowsOnOverlap() {
        when(spiderJobRepository.findActive()).thenReturn(List.of(activeJob("GROUP:g")));

        service.checkNotLocked(List.of("DATASET:a"));
        var error = assertThrows(LsbException.class, () -> service.checkNotLocked(List.of("DATASET:a", "GROUP:g")));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
    }

    @Test
    void runWhenIdleRejectsWhileJobsAreActive() {
        AtomicBoolean ran = new AtomicBoolean();
        when(spiderJobRepository.findActive()).thenReturn(List.of(activeJob("DATASET:a")));

        var error = assertThrows(LsbException.class, () -> service.runWhenIdle(() -> ran.set(true)));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertFalse(ran.get());
    }

    @Test
    void runWhenIdleRunsActionWithoutActiveJobs() {
        AtomicBoolean ran = new AtomicBoolean();

        service.runWhenIdle(() -> ran.set(true));

        assertTrue(ran.get());
    }

    @Test
    void startupMarksOwnInterruptedJobsAndDeletesExpiredHistory() {
        SpiderJob expired = finishedJob("old", LocalDateTime.now().minusDays(Global.SPIDER_JOB_KEEP_DAYS + 1));
        SpiderJob recent = finishedJob("recent", LocalDateTime.now().minusDays(1));
        when(spiderJobRepository.findFinished()).thenReturn(List.of(expired, recent));

        service.onReady();

        verify(spiderJobRepository).markInstanceActiveAsFailed(eq("8081"),
                eq(SpiderJobServiceImpl.INTERRUPTED_MESSAGE), any(LocalDateTime.class));
        verify(spiderJobRepository).deleteAllByIdInBatch(List.of("old"));
        verify(heartbeatScheduler).scheduleAtFixedRate(any(Runnable.class),
                eq((long) Global.SPIDER_JOB_HEARTBEAT_SECONDS), eq((long) Global.SPIDER_JOB_HEARTBEAT_SECONDS),
                eq(TimeUnit.SECONDS));
    }

    private static SpiderJobRequest request(String lockKey, SpiderJobTask task) {
        String datasetName = lockKey.substring(lockKey.indexOf(':') + 1);
        return new SpiderJobRequest(Global.SpiderJobType.DATASET, "刷新資料集 " + datasetName, List.of(lockKey),
                Map.of("datasetName", datasetName), task);
    }

    private SpiderJob activeJob(String... lockKeys) {
        SpiderJob job = spiderJobMapper.toEntity(new SpiderJobTO("active", Global.SpiderJobType.GROUP_DATASET,
                "刷新群組 g", List.of(lockKeys), "db-a", Map.of(), Global.SpiderJobStatus.RUNNING, null,
                Instant.now(), Instant.now(), null));
        job.setInstanceKey("8081");
        job.setHeartbeatTime(LocalDateTime.now());
        return job;
    }

    private static SpiderJob finishedJob(String jobId, LocalDateTime createTime) {
        SpiderJob job = new SpiderJob();
        job.setJobId(jobId);
        job.setStatus(Global.SpiderJobStatus.SUCCESS);
        job.setCreateTime(createTime);
        return job;
    }
}
