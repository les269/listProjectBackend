package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.repository.local.spider.SpiderJobRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.Query;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 以實際 SQLite 執行 local.sql 與 spider_job repository 的 native SQL。 */
class SpiderJobRepositoryQueryTest {
    @TempDir
    Path directory;
    private Connection connection;

    @BeforeEach
    void setup() throws Exception {
        connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("local.db"));
        String script;
        try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/local.sql"))) {
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        try (var statement = connection.createStatement()) {
            for (String sql : script.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
        insert("queued", "8081", "QUEUED", "2026-12-07 10:00:00");
        insert("running", "8081", "RUNNING", "2026-12-07 09:00:00");
        insert("other-instance", "8080", "RUNNING", "2026-12-07 08:00:00");
        insert("done", "8081", "SUCCESS", "2026-12-07 07:00:00");
        insert("failed", "8081", "FAILED", "2026-12-07 06:00:00");
    }

    @AfterEach
    void close() throws Exception {
        connection.close();
    }

    @Test
    void findsActiveAndFinishedJobs() throws Exception {
        assertEquals(List.of("other-instance", "running", "queued"),
                query(sql("findActive"), "job_id"));
        assertEquals(List.of("done", "failed"), query(sql("findFinished") + " ORDER BY job_id", "job_id"));
        assertEquals(List.of("queued", "running"), query(sql("findLatest", int.class), "job_id", 2));
    }

    @Test
    void updatesRunningAndFinishedState() throws Exception {
        String markRunning = sql("markRunning", String.class, LocalDateTime.class);
        String finish = sql("finish", String.class, String.class, String.class, LocalDateTime.class);
        assertEquals(1, execute(markRunning, "2026-12-07 10:01:00", "2026-12-07 10:01:00", "queued"));
        assertEquals(1, execute(finish, "SUCCESS", "ok", "2026-12-07 10:02:00", "running"));

        assertEquals(List.of("RUNNING|2026-12-07 10:01:00"), query(
                "SELECT status || '|' || heartbeat_time AS value FROM spider_job WHERE job_id = 'queued'", "value"));
        assertEquals(List.of("SUCCESS|ok"), query(
                "SELECT status || '|' || message AS value FROM spider_job WHERE job_id = 'running'", "value"));
    }

    @Test
    void failedJobIsNeitherStartedNorOverwritten() throws Exception {
        assertEquals(1, execute(sql("markFailed", List.class, String.class, LocalDateTime.class),
                "manual", "2026-12-07 10:01:00", "queued"));
        assertEquals(0, execute(sql("markFailed", List.class, String.class, LocalDateTime.class),
                "manual", "2026-12-07 10:01:00", "done"));

        assertEquals(0, execute(sql("markRunning", String.class, LocalDateTime.class),
                "2026-12-07 10:02:00", "2026-12-07 10:02:00", "queued"));
        assertEquals(0, execute(sql("finish", String.class, String.class, String.class, LocalDateTime.class),
                "SUCCESS", "ok", "2026-12-07 10:03:00", "queued"));
        assertEquals(List.of("FAILED|manual"), query(
                "SELECT status || '|' || message AS value FROM spider_job WHERE job_id = 'queued'", "value"));
    }

    @Test
    void heartbeatUpdatesOnlyOwnActiveJobs() throws Exception {
        assertEquals(2, execute(sql("heartbeat", String.class, LocalDateTime.class), "2026-12-07 10:05:00", "8081"));

        assertEquals(List.of("queued", "running"), query(
                "SELECT job_id FROM spider_job WHERE heartbeat_time IS NOT NULL ORDER BY job_id", "job_id"));
    }

    @Test
    void marksOnlyOwnInstanceActiveJobsAsFailed() throws Exception {
        execute(sql("markInstanceActiveAsFailed", String.class, String.class, LocalDateTime.class),
                "interrupted", "2026-12-07 11:00:00", "8081");

        assertEquals(List.of("failed", "queued", "running"),
                query("SELECT job_id FROM spider_job WHERE status = 'FAILED' ORDER BY job_id", "job_id"));
        assertEquals(List.of("other-instance"), query(sql("findActive"), "job_id"));
    }

    private void insert(String jobId, String instanceKey, String status, String createTime) throws Exception {
        execute("INSERT INTO spider_job(job_id, job_type, lock_keys, instance_key, status, create_time) "
                + "VALUES (?, 'DATASET', '[]', ?, ?, ?)", jobId, instanceKey, status, createTime);
    }

    private static String sql(String method, Class<?>... types) throws Exception {
        return SpiderJobRepository.class.getMethod(method, types).getAnnotation(Query.class).value()
                .replaceAll(":\\w+", "?");
    }

    private int execute(String sql, Object... params) throws Exception {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            return statement.executeUpdate();
        }
    }

    private List<String> query(String sql, String column, Object... params) throws Exception {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            var values = new ArrayList<String>();
            try (var result = statement.executeQuery()) {
                while (result.next()) {
                    values.add(result.getString(column));
                }
            }
            return values;
        }
    }
}
