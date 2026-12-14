package com.lsb.listProjectBackend.service.schedule.handler;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.domain.connection.DatabaseConfigTO;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.service.connection.DatabaseConfigService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 以 SQLite {@code VACUUM INTO} 產生一致的線上備份。
 * <p>
 * 備份目錄固定為 {@code %APPDATA%\listProjectData\backup}，同一來源只保留最新
 * {@value #KEEP_COUNT} 份。
 * <p>
 * 備份目標由 params 決定，不使用 targetId：
 * <ul>
 * <li>{@code isFixed = true}：{@code configId} 為固定值
 * <ul>
 * <li>{@code LOCAL}：備份 local DB（local.sqlite）</li>
 * <li>{@code CURRENT}：備份執行當下選定的 dynamic DB；非 SQLite 時記為 SKIPPED</li>
 * </ul>
 * </li>
 * <li>{@code isFixed = false}（預設）：{@code configId} 為
 * database_config.config_id，必須是 SQLite</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class SqliteBackupTaskHandler implements LocalScheduledTaskHandler {
    public static final String BACKUP_DIR_NAME = "backup";
    public static final int KEEP_COUNT = 5;
    public static final String PARAM_CONFIG_ID = "configId";
    public static final String PARAM_IS_FIXED = "isFixed";
    private static final String JDBC_SQLITE_PREFIX = "jdbc:sqlite:";
    private static final String BACKUP_EXTENSION = ".sqlite";
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");

    private final DatabaseConfigService databaseConfigService;
    private final SettingService settingService;

    /** params 指定的備份目標。 */
    private record BackupTarget(String configId, boolean fixed) {
    }

    /** 要備份的來源：檔名前綴與 JDBC URL。 */
    private record BackupSource(String label, String jdbcUrl) {
    }

    @Override
    public Global.LocalScheduledTaskType type() {
        return Global.LocalScheduledTaskType.SQLITE_BACKUP;
    }

    @Override
    public void validate(LocalScheduledTaskTO task) {
        BackupTarget target = readTarget(task.params());
        if (target.fixed()) {
            return;
        }
        DatabaseConfigTO config = getConfig(target.configId());
        if (config.databaseType() != Global.DatabaseType.SQLITE) {
            throw new LsbException(ErrorCode.SQLITE_BACKUP_NOT_SQLITE, "configId", target.configId());
        }
    }

    @Override
    public LocalScheduledTaskResult execute(LocalScheduledTaskTO task) throws IOException, SQLException {
        Optional<BackupSource> source = resolveSource(readTarget(task.params()));
        if (source.isEmpty()) {
            return LocalScheduledTaskResult.skipped("目前選定的 dynamic DB 不是 SQLite，略過備份");
        }

        Path backupDir = backupDir();
        Files.createDirectories(backupDir);
        String label = source.get().label();
        // 檔名的時間戳記給人看，使用系統時區
        LocalDateTime now = LocalDateTime.now(settingService.getSystemTimeZone().toZoneId());
        Path backupFile = backupDir.resolve(label + "_" + now.format(TIMESTAMP_FORMAT) + BACKUP_EXTENSION);
        vacuumInto(source.get().jdbcUrl(), backupFile);
        int deleted = deleteOldBackups(backupDir, label);

        return LocalScheduledTaskResult.success("已備份至 " + backupFile + (deleted > 0 ? "，刪除 " + deleted + " 份舊備份" : ""));
    }

    /**
     * 讀取 params.configId 與 params.isFixed；isFixed 時 configId 只能是 LOCAL 或 CURRENT。
     */
    private static BackupTarget readTarget(Map<String, Object> params) {
        Map<String, Object> values = params == null ? Map.of() : params;
        Object configId = values.get(PARAM_CONFIG_ID);
        if (configId == null || Utils.isBlank(configId.toString())) {
            throw new LsbException(ErrorCode.SQLITE_BACKUP_CONFIG_ID_REQUIRED);
        }
        Object isFixed = values.get(PARAM_IS_FIXED);
        boolean fixed = isFixed != null && Boolean.parseBoolean(isFixed.toString().trim());
        BackupTarget target = new BackupTarget(configId.toString().trim(), fixed);
        if (fixed && !isLocal(target) && !isCurrent(target)) {
            throw new LsbException(ErrorCode.SQLITE_BACKUP_FIXED_TARGET_INVALID, Map.of("configId", target.configId(),
                    "allowed", List.of(Global.SQLITE_BACKUP_TARGET_LOCAL, Global.SQLITE_BACKUP_TARGET_CURRENT)));
        }
        return target;
    }

    private Optional<BackupSource> resolveSource(BackupTarget target) {
        if (isLocal(target)) {
            return Optional.of(new BackupSource("local",
                    JDBC_SQLITE_PREFIX + Utils.getDefaultFilePath(Global.LOCAL_SQLITE_FILE_NAME)));
        }
        String configId = isCurrent(target) ? settingService.getCurrentDatabaseId() : target.configId();
        DatabaseConfigTO config = getConfig(configId);
        if (config.databaseType() != Global.DatabaseType.SQLITE) {
            if (isCurrent(target)) {
                return Optional.empty();
            }
            throw new LsbException(ErrorCode.SQLITE_BACKUP_NOT_SQLITE, "configId", configId);
        }
        if (Utils.isBlank(config.jdbcUrl()) || !config.jdbcUrl().startsWith(JDBC_SQLITE_PREFIX)) {
            throw new LsbException(ErrorCode.SQLITE_BACKUP_JDBC_URL_INVALID, "jdbcUrl", config.jdbcUrl());
        }
        return Optional.of(new BackupSource(toFileLabel(config.configName()), config.jdbcUrl()));
    }

    private DatabaseConfigTO getConfig(String configId) {
        DatabaseConfigTO config = databaseConfigService.getById(configId);
        if (config == null) {
            throw new LsbException(ErrorCode.DATABASE_CONFIG_NOT_FOUND, "configId", configId);
        }
        return config;
    }

    private static boolean isLocal(BackupTarget target) {
        return target.fixed() && Global.SQLITE_BACKUP_TARGET_LOCAL.equalsIgnoreCase(target.configId());
    }

    private static boolean isCurrent(BackupTarget target) {
        return target.fixed() && Global.SQLITE_BACKUP_TARGET_CURRENT.equalsIgnoreCase(target.configId());
    }

    // VACUUM INTO 會將資料庫內容寫入指定檔案，並自動壓縮、重建索引，產生一致的備份。
    // VACUUM INTO 是 SQLite 的指令
    private static void vacuumInto(String jdbcUrl, Path backupFile) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl);
                PreparedStatement statement = connection.prepareStatement("VACUUM INTO ?")) {
            statement.setString(1, backupFile.toAbsolutePath().toString());
            statement.execute();
        }
    }

    /** 備份目錄：%APPDATA%\listProjectData\backup。 */
    public static Path backupDir() {
        return Utils.getDefaultDirectoryPath().resolve(BACKUP_DIR_NAME);
    }

    /** 刪除同一來源超過 KEEP_COUNT 份的舊備份。檔名含時間戳，可直接以字典序排序。 */
    private static int deleteOldBackups(Path backupDir, String label) throws IOException {
        Pattern pattern = Pattern
                .compile(Pattern.quote(label) + "_\\d{8}_\\d{6}_\\d{3}" + Pattern.quote(BACKUP_EXTENSION));
        List<Path> backups;
        try (Stream<Path> files = Files.list(backupDir)) {
            backups = files.filter(Files::isRegularFile)
                    .filter(path -> pattern.matcher(path.getFileName().toString()).matches())
                    .sorted(Comparator.comparing((Path path) -> path.getFileName().toString()).reversed())
                    .toList();
        }
        List<Path> expired = backups.stream().skip(KEEP_COUNT).toList();
        for (Path path : expired) {
            Files.deleteIfExists(path);
        }
        return expired.size();
    }

    /** dynamic DB 備份檔名一律加上 dynamic_ 前綴，避免與 local 備份撞名。 */
    private static String toFileLabel(String name) {
        String label = Utils.windowsFileNameReplace(name).replaceAll("\\s+", "_");
        return label.isBlank() ? "dynamic" : "dynamic_" + label;
    }
}
