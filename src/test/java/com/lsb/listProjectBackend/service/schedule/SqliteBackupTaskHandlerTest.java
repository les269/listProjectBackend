package com.lsb.listProjectBackend.service.schedule;

import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.domain.connection.DatabaseConfigTO;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.service.connection.DatabaseConfigService;
import com.lsb.listProjectBackend.service.schedule.handler.LocalScheduledTaskResult;
import com.lsb.listProjectBackend.service.schedule.handler.SqliteBackupTaskHandler;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SqliteBackupTaskHandlerTest {
    @TempDir
    Path directory;

    private final DatabaseConfigService configs = mock(DatabaseConfigService.class);
    private final SettingService settings = mock(SettingService.class);
    private final SqliteBackupTaskHandler handler = new SqliteBackupTaskHandler(configs, settings);
    private String originalUserHome;
    private Path source;
    private Path backupDir;

    @BeforeEach
    void setup() throws Exception {
        // 備份目錄固定在 user.home 底下，測試時改指向暫存目錄，避免寫到開發者的 AppData
        originalUserHome = System.getProperty("user.home");
        System.setProperty("user.home", directory.toString());
        backupDir = SqliteBackupTaskHandler.backupDir();
        assertTrue(backupDir.startsWith(directory));

        source = directory.resolve("source.db");
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + source);
                var statement = connection.createStatement()) {
            statement.execute("CREATE TABLE item (name TEXT)");
            statement.execute("INSERT INTO item VALUES ('hello')");
        }
        when(settings.getSystemTimeZone()).thenReturn(Global.Timezones.ASIA_TAIPEI);
        when(configs.getById("main")).thenReturn(config("main", Global.DatabaseType.SQLITE, "jdbc:sqlite:" + source));
        when(configs.getById("pg")).thenReturn(config("pg", Global.DatabaseType.POSTGRESQL,
                "jdbc:postgresql://localhost/db"));
    }

    @AfterEach
    void restoreUserHome() {
        System.setProperty("user.home", originalUserHome);
    }

    @Test
    void backsUpSqliteWithVacuumInto() throws Exception {
        LocalScheduledTaskResult result = handler.execute(task("main"));

        assertEquals(Global.ScheduledTaskStatus.SUCCESS, result.status());
        List<Path> backups = listBackups();
        assertEquals(1, backups.size());
        assertTrue(backups.getFirst().getFileName().toString().startsWith("dynamic_main_"));
        try (var connection = DriverManager.getConnection("jdbc:sqlite:" + backups.getFirst());
                var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT name FROM item")) {
            assertTrue(rows.next());
            assertEquals("hello", rows.getString(1));
        }
    }

    @Test
    void keepsOnlyLatestBackups() throws Exception {
        Files.createDirectories(backupDir);
        for (int day = 1; day <= SqliteBackupTaskHandler.KEEP_COUNT; day++) {
            Files.createFile(backupDir.resolve("dynamic_main_202001%02d_000000_000.sqlite".formatted(day)));
        }
        Files.createFile(backupDir.resolve("dynamic_other_20200101_000000_000.sqlite"));

        handler.execute(task("main"));

        List<String> names = listBackups().stream().map(path -> path.getFileName().toString()).toList();
        long mainCount = names.stream().filter(name -> name.startsWith("dynamic_main_")).count();
        assertEquals(SqliteBackupTaskHandler.KEEP_COUNT, mainCount);
        assertFalse(names.contains("dynamic_main_20200101_000000_000.sqlite"));
        assertTrue(names.contains("dynamic_main_20200102_000000_000.sqlite"));
        assertTrue(names.contains("dynamic_other_20200101_000000_000.sqlite"));
    }

    @Test
    void skipsCurrentDatabaseWhenItIsNotSqlite() throws Exception {
        when(settings.getCurrentDatabaseId()).thenReturn("pg");

        LocalScheduledTaskResult result = handler.execute(fixedTask(Global.SQLITE_BACKUP_TARGET_CURRENT));

        assertEquals(Global.ScheduledTaskStatus.SKIPPED, result.status());
        assertFalse(Files.exists(backupDir));
    }

    @Test
    void backsUpCurrentDatabaseById() throws Exception {
        when(settings.getCurrentDatabaseId()).thenReturn("main");

        LocalScheduledTaskResult result = handler.execute(fixedTask(Global.SQLITE_BACKUP_TARGET_CURRENT));

        assertEquals(Global.ScheduledTaskStatus.SUCCESS, result.status());
        assertTrue(listBackups().getFirst().getFileName().toString().startsWith("dynamic_main_"));
    }

    @Test
    void rejectsInvalidSettings() {
        assertThrows(LsbException.class, () -> handler.validate(task("pg")));
        assertThrows(LsbException.class, () -> handler.validate(task("missing")));
        assertThrows(LsbException.class, () -> handler.validate(task(" ")));
        assertThrows(LsbException.class, () -> handler.validate(withParams(null)));
        // isFixed 時只接受 LOCAL、CURRENT
        assertThrows(LsbException.class, () -> handler.validate(fixedTask("main")));
        // 沒有 isFixed 時，LOCAL 會被當成 configId 查詢
        assertThrows(LsbException.class, () -> handler.validate(task(Global.SQLITE_BACKUP_TARGET_LOCAL)));

        handler.validate(task("main"));
        handler.validate(fixedTask(Global.SQLITE_BACKUP_TARGET_LOCAL));
        handler.validate(fixedTask(Global.SQLITE_BACKUP_TARGET_CURRENT));
        handler.validate(withParams(Map.of("configId", "main", "isFixed", "false")));
    }

    private List<Path> listBackups() throws Exception {
        try (Stream<Path> files = Files.list(backupDir)) {
            return files.sorted().toList();
        }
    }

    /** 指定 database_config 的 configId。 */
    private static LocalScheduledTaskTO task(String configId) {
        return withParams(Map.of("configId", configId));
    }

    /** 固定目標：LOCAL 或 CURRENT。 */
    private static LocalScheduledTaskTO fixedTask(String configId) {
        return withParams(Map.of("configId", configId, "isFixed", true));
    }

    private static LocalScheduledTaskTO withParams(Map<String, Object> params) {
        return ScheduleTestData.task("t1", Global.LocalScheduledTaskType.SQLITE_BACKUP, null,
                Global.ScheduleType.NONE, null, null, null, false, null, params, true);
    }

    private static DatabaseConfigTO config(String name, Global.DatabaseType type, String jdbcUrl) {
        return new DatabaseConfigTO(name, name, type, jdbcUrl, null, null, null, null, null, null, null, null,
                1, null, null, null);
    }
}
