CREATE TABLE IF NOT EXISTS database_config (
    config_id TEXT PRIMARY KEY,
    config_name TEXT NOT NULL UNIQUE,
    database_type TEXT NOT NULL,  -- 'SQLite', 'PostgreSQL', 'MySQL', 'MariaDB', 'Oracle', etc.
    jdbc_url TEXT NOT NULL,  -- 完整的 JDBC URL，例如: jdbc:sqlite:/path/to/db.sqlite 或 jdbc:postgresql://host:port/database
    driver_class_name TEXT NOT NULL,  -- Driver class name，例如: org.sqlite.JDBC, org.postgresql.Driver
    host TEXT,  -- 主機地址（SQLite 不需要）
    port INTEGER,  -- 埠號（SQLite 不需要）
    database_name TEXT,  -- 資料庫名稱
    username TEXT,  -- 使用者名稱（SQLite 不需要）
    password TEXT,  -- 密碼（SQLite 不需要，建議加密儲存）
    hibernate_dialect TEXT,  -- Hibernate Dialect，例如: org.hibernate.community.dialect.SQLiteDialect
    additional_properties TEXT,  -- 其他設定（JSON 格式），例如: {"ssl": true, "connectionTimeout": 30000}
    enabled INTEGER NOT NULL DEFAULT 1,  -- 是否啟用 (1=啟用, 0=停用)
    description TEXT,  -- 描述說明
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 建立索引以加快查詢
CREATE INDEX IF NOT EXISTS idx_database_config_name ON database_config(config_name);
CREATE INDEX IF NOT EXISTS idx_database_config_type ON database_config(database_type);
CREATE INDEX IF NOT EXISTS idx_database_config_enabled ON database_config(enabled);


create TABLE IF NOT EXISTS setting (
    name TEXT PRIMARY KEY,
    description TEXT,
    value TEXT,
    enabled TEXT,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 新增 disk 資料表，用來儲存硬碟資訊
CREATE TABLE IF NOT EXISTS disk (
    disk TEXT PRIMARY KEY, -- 磁碟識別 (例如: C:, /dev/sda1)
    total_space BIGINT NOT NULL DEFAULT 0, -- 總容量 (bytes)
    free_space BIGINT NOT NULL DEFAULT 0,  -- 空閒空間 (bytes)
    usable_space BIGINT NOT NULL DEFAULT 0, -- 可用空間 (bytes)
    update_date DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP -- 最後更新時間
);

CREATE INDEX IF NOT EXISTS idx_disk_update_date ON disk(update_date);

-- 本機排程任務（系統層級，例如磁碟刷新、SQLite 備份）
CREATE TABLE IF NOT EXISTS local_scheduled_task (
    task_id TEXT PRIMARY KEY,
    task_type TEXT NOT NULL, -- DISK_REFRESH / SQLITE_BACKUP
    target_id TEXT, -- 任務目標，依類型而定，目前的類型都不使用
    schedule_type TEXT NOT NULL, -- NONE / ONCE / INTERVAL
    interval_value INTEGER, -- ONCE 為延遲量，INTERVAL 為間隔量
    interval_unit TEXT, -- YEAR / MONTH / WEEK / DAY / HOUR / MINUTE / SECOND / MILLI_SECOND
    start_time DATETIME, -- 第一次執行時間（time_zone 的當地時間，空值時為 system_time_zone 的當地時間），ONCE 由後端以儲存時間加延遲計算
    force_run_on_startup INTEGER NOT NULL DEFAULT 0, -- 1=啟動時強制執行一次，停用中的任務一律不執行
    time_zone TEXT, -- Global.Timezones 名稱，例如 GMT_P08，空值使用 setting.system_time_zone
    params TEXT, -- 任務參數 JSON
    enabled INTEGER NOT NULL DEFAULT 1, -- 1=啟用 0=停用
    description TEXT,
    last_run_time DATETIME,
    last_status TEXT, -- RUNNING / SUCCESS / FAILED / SKIPPED
    last_message TEXT,
    created_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_local_scheduled_task_target ON local_scheduled_task(task_type, target_id);

-- 本機排程任務執行紀錄
CREATE TABLE IF NOT EXISTS local_scheduled_task_log (
    log_id INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id TEXT NOT NULL,
    trigger_type TEXT NOT NULL, -- SCHEDULE / STARTUP / MANUAL
    start_time DATETIME NOT NULL,
    end_time DATETIME,
    status TEXT NOT NULL, -- RUNNING / SUCCESS / FAILED / SKIPPED
    message TEXT
);

CREATE INDEX IF NOT EXISTS idx_local_scheduled_task_log_task ON local_scheduled_task_log(task_id, log_id);

-- 爬蟲背景任務：防止相同動作重複執行，並提供前端顯示執行中的項目
CREATE TABLE IF NOT EXISTS spider_job (
    job_id TEXT PRIMARY KEY,
    job_type TEXT NOT NULL, -- PAGINATION / DATASET / DATASET_GROUP / GROUP_DATASET
    description TEXT, -- 顯示用的任務說明，例如「分頁爬蟲 xxx」
    lock_keys TEXT NOT NULL, -- JSON 陣列，例如 ["DATASET:a"]，與進行中任務的鎖有交集時不可送出
    database_key TEXT, -- 送出時選定的 dynamic DB
    instance_key TEXT NOT NULL, -- 執行任務的程序（server.port），重啟時只清理自己殘留的任務
    params TEXT, -- 任務參數 JSON
    status TEXT NOT NULL, -- QUEUED / RUNNING / SUCCESS / FAILED
    message TEXT,
    create_time DATETIME NOT NULL,
    start_time DATETIME,
    end_time DATETIME,
    heartbeat_time DATETIME -- 執行中的程序定期更新，太久沒更新代表程序已終止，任務視為失敗並釋放鎖
);

CREATE INDEX IF NOT EXISTS idx_spider_job_status ON spider_job(status);
