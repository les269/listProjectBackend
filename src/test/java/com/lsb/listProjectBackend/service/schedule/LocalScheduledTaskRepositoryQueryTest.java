package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskLogRepository;
import com.lsb.listProjectBackend.repository.local.schedule.LocalScheduledTaskRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.Query;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 以實際 SQLite 執行 local.sql 與本機排程 repository 的 native SQL。
 */
class LocalScheduledTaskRepositoryQueryTest {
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
    }

    @AfterEach
    void close() throws Exception {
        connection.close();
    }

    @Test
    void findsTaskByTypeAndNullTargetId() throws Exception {
        execute("INSERT INTO local_scheduled_task(task_id, task_type, target_id, schedule_type) VALUES (?, ?, ?, ?)",
                "t1", "DISK_REFRESH", null, "NONE");
        execute("INSERT INTO local_scheduled_task(task_id, task_type, target_id, schedule_type) VALUES (?, ?, ?, ?)",
                "t2", "SQLITE_BACKUP", "LOCAL", "INTERVAL");

        assertEquals(List.of("t1"), queryIds(sql(LocalScheduledTaskRepository.class, "findByTaskTypeAndTargetId",
                String.class, String.class), "task_id", "DISK_REFRESH", ""));
        assertEquals(List.of("t2"), queryIds(sql(LocalScheduledTaskRepository.class, "findByTaskTypeAndTargetId",
                String.class, String.class), "task_id", "SQLITE_BACKUP", "LOCAL"));
    }

    @Test
    void keepsOnlyLatestLogsPerTask() throws Exception {
        for (int i = 0; i < 5; i++) {
            execute("INSERT INTO local_scheduled_task_log(task_id, trigger_type, start_time, status) VALUES (?, ?, ?, ?)",
                    "t1", "SCHEDULE", "2026-11-30 00:00:0" + i, "SUCCESS");
        }
        execute("INSERT INTO local_scheduled_task_log(task_id, trigger_type, start_time, status) VALUES (?, ?, ?, ?)",
                "other", "SCHEDULE", "2026-11-30 00:00:00", "SUCCESS");

        String deleteOverflow = sql(LocalScheduledTaskLogRepository.class, "deleteOverflow", String.class, int.class);
        execute(deleteOverflow, "t1", "t1", 2);

        String latest = sql(LocalScheduledTaskLogRepository.class, "findLatestByTaskId", String.class, int.class);
        assertEquals(List.of("5", "4"), queryIds(latest, "log_id", "t1", 10));
        assertEquals(List.of("6"), queryIds(latest, "log_id", "other", 10));
    }

    @Test
    void appliesSchemaDefaultsAndDisablesTask() throws Exception {
        execute("INSERT INTO local_scheduled_task(task_id, task_type, schedule_type) VALUES (?, ?, ?)",
                "t1", "DISK_REFRESH", "ONCE");
        assertEquals(List.of("t1"), queryIds(sql(LocalScheduledTaskRepository.class, "findAllEnabled"), "task_id"));
        assertEquals(List.of("0"), queryIds("SELECT force_run_on_startup FROM local_scheduled_task", "force_run_on_startup"));

        execute(sql(LocalScheduledTaskRepository.class, "disableTask", String.class), "t1");

        assertEquals(List.of(), queryIds(sql(LocalScheduledTaskRepository.class, "findAllEnabled"), "task_id"));
    }

    @Test
    void findsRunnableTaskOnlyWhenEnabledOrManual() throws Exception {
        execute("INSERT INTO local_scheduled_task(task_id, task_type, schedule_type, enabled) VALUES (?, ?, ?, ?)",
                "on", "DISK_REFRESH", "NONE", 1);
        execute("INSERT INTO local_scheduled_task(task_id, task_type, schedule_type, enabled) VALUES (?, ?, ?, ?)",
                "off", "DISK_REFRESH", "NONE", 0);
        String findRunnable = sql(LocalScheduledTaskRepository.class, "findRunnable", String.class, boolean.class);

        assertEquals(List.of("on"), queryIds(findRunnable, "task_id", "on", false));
        assertEquals(List.of("on"), queryIds(findRunnable, "task_id", "on", true));
        assertEquals(List.of(), queryIds(findRunnable, "task_id", "off", false));
        assertEquals(List.of("off"), queryIds(findRunnable, "task_id", "off", true));
        assertEquals(List.of(), queryIds(findRunnable, "task_id", "missing", true));
    }

    @Test
    void marksInterruptedRunsAsFailed() throws Exception {
        execute("INSERT INTO local_scheduled_task(task_id, task_type, schedule_type, last_status) VALUES (?, ?, ?, ?)",
                "t1", "DISK_REFRESH", "NONE", "RUNNING");
        execute("INSERT INTO local_scheduled_task_log(task_id, trigger_type, start_time, status) VALUES (?, ?, ?, ?)",
                "t1", "SCHEDULE", "2026-11-30 00:00:00", "RUNNING");

        execute(sql(LocalScheduledTaskRepository.class, "markRunningAsFailed", String.class), "interrupted");
        execute(sql(LocalScheduledTaskLogRepository.class, "markRunningAsFailed",
                java.time.LocalDateTime.class, String.class), "2026-11-30 00:01:00", "interrupted");

        assertEquals(List.of("FAILED"), queryIds("SELECT last_status FROM local_scheduled_task", "last_status"));
        assertEquals(List.of("FAILED"), queryIds("SELECT status FROM local_scheduled_task_log", "status"));
    }

    private static String sql(Class<?> repository, String method, Class<?>... types) throws Exception {
        return repository.getMethod(method, types).getAnnotation(Query.class).value().replaceAll(":\\w+", "?");
    }

    private void execute(String sql, Object... params) throws Exception {
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            statement.executeUpdate();
        }
    }

    private List<String> queryIds(String sql, String column, Object... params) throws Exception {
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
