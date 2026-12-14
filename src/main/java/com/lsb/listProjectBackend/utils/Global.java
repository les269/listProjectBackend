package com.lsb.listProjectBackend.utils;

import java.time.ZoneId;

public class Global {

    public static final String LOCAL_SQLITE_FILE_NAME = "local.sqlite";
    public static final String LOCAL_SQL_FILE_NAME = "local.sql";
    public static final String DYNAMIC_SQLITE_FILE_NAME = "dynamic.sqlite";
    public static final String DYNAMIC_SQL_FILE_NAME = "dynamic.sql";
    public static final String DYNAMIC_POSTGRESQL_SQL_FILE_NAME = "dynamic-postgresql.sql";
    public static final String CURRENT_DYNAMIC_DB_SETTING_NAME = "current_dynamic_database";
    public static final String DEFAULT_DYNAMIC_DB_KEY = "default";
    /** 伺服器時區，啟動時設為 JVM 預設時區；DB 存的時間點（LocalDateTime）都是 UTC。 */
    public static final String SERVER_TIME_ZONE = "UTC";
    /** 系統時區設定：使用者所在的時區，用於排程預設時區、爬蟲的「現在」與前端顯示。值為 {@link Timezones} 名稱。 */
    public static final String SYSTEM_TIME_ZONE_SETTING_NAME = "system_time_zone";
    /** system_time_zone 不存在或不合法時使用的時區。 */
    public static final Timezones DEFAULT_SYSTEM_TIME_ZONE = Timezones.UTC;

    public enum ThemeHeaderType {
        imageList, table
    }

    public enum ThemeImageType {
        key, url
    }

    public enum ThemeLabelType {
        string, stringSplit, seq, fileSize, stringArray, date
    }

    public enum ThemeCustomType {
        openUrl, writeNote, copyValue, buttonIconBoolean, buttonIconFill, buttonInputUrl, apiConfig, deleteFile, moveTo,
        openFolder
    }

    public enum ThemeTopCustomType {
        openUrl, writeNote, apiConfig
    }

    public enum HttpMethodType {
        get, post, delete, put
    }

    public enum ApiRequestBodyType {
        none("none"), formData("form-data"), formUrlEncoded("x-www-form-urlencoded"),
        text("text"), javascript("javascript"), json("json"), html("html"), xml("xml");

        private final String value;

        ApiRequestBodyType(String value) {
            this.value = value;
        }

        @com.fasterxml.jackson.annotation.JsonValue
        public String getValue() {
            return value;
        }
    }

    public enum DatasetConfigType {
        file, folder, all, text, pagination
    }

    public enum DatasetFieldType {
        path, fileName, fixedString, fileSize
    }

    public enum GroupDatasetFieldType {
        string, stringArray, number, date, jsonObject, jsonArray
    }

    public enum GroupDatasetConfigType {
        spider, api
    }

    public enum OpenWindowTargetType {
        _self, _blank, _parent, _top
    }

    public enum UpdateIntervalType {
        year, month, day
    }

    public enum QuickRefreshType {
        params, url
    }

    public enum ThemeItemType {
        IMAGE, LABEL, DATASET, CUSTOM, TAG, OTHERSETTING, TOPCUSTOM
    }

    public enum CookieListMapType {
        SPIDER, API, SPIDER_PAGINATION
    }

    public enum HeadersMapType {
        SPIDER, API, SPIDER_PAGINATION
    }

    public enum SpiderUrlType {
        BY_PARAMS, BY_PRIME_KEY
    }

    public enum ExtractionRuleMode {
        SELECT, JSON_PATH
    }

    public enum ExtractionStepCondition {
        ALWAYS,
        IF_KEY_EMPTY,
        IF_KEY_NOT_EMPTY,
        CONTAINS,
        NOT_CONTAINS,
        EQUALS,
        NOT_EQUALS,
        MATCHES,
        NOT_MATCHES,
        GREATER_THAN_OR_EQUAL,
        LESS_THAN_OR_EQUAL
    }

    public enum ValuePipelineType {
        REPLACE_VALUE_MAP,
        FIXED_VALUE,
        FIXED_JSON_VALUE,
        CURRENT_DATA_KEY,
        EXTRACT_ATTR,
        EXTRACT_OWN_TEXT,
        EXTRACT_OBJECTS,
        REPLACE_REGULAR,
        SPLIT_TEXT,
        JOIN_ARRAY_TO_STRING,
        CONVERT_TO_ARRAY,
        FIRST_VALUE,
        LAST_VALUE,
        COMBINE_TO_STRING,
        COMBINE_BY_KEY,
        MERGE_MULTI_OBJ_TO_ARRAY,
        MERGE_MULTI_ARRAY_TO_ARRAY,
        CONVERT_TO_CASE,
        CURRENT_TIME,
        TIME_FORMAT,
        CHINESE_CONVERT,
        INSERT,
        DELETE,
        DELETE_PATHS,
        MOVE_CHAR,
        CALCULATE,
        FETCH_COOKIE,
        FETCH_HEADER,
        FETCH_CURRENT_DATA,
        INITIAL_KEYS
    }

    public enum PositionType {
        START,
        END,
        NTH
    }

    public enum ConvertToCaseType {
        UPPER,
        LOWER,
        FIRST_UPPER,
        FIND_FIRST_UPPER
    }

    public enum ChineseConvertType {
        SIMPLIFIED_TO_TRADITIONAL,
        TRADITIONAL_TO_SIMPLIFIED
    }

    public enum ZhConverterUtilType {
        ZH_CONVERTER_UTIL,
        ZH_TW_CONVERTER_UTIL,
        ZH_HK_CONVERTER_UTIL,
        ZH_JP_CONVERTER_UTIL
    }

    /**
     * 時區選項：GMT_* 為固定偏移，沒有夏令時間；地區時區使用 IANA 名稱，會依夏令時間自動調整。
     */
    public enum Timezones {
        GMT_M12("GMT-12:00"),
        GMT_M11("GMT-11:00"),
        GMT_M10("GMT-10:00"),
        GMT_M09("GMT-09:00"),
        GMT_M08("GMT-08:00"),
        GMT_M07("GMT-07:00"),
        GMT_M06("GMT-06:00"),
        GMT_M05("GMT-05:00"),
        GMT_M04("GMT-04:00"),
        GMT_M03("GMT-03:00"),
        GMT_M02("GMT-02:00"),
        GMT_M01("GMT-01:00"),
        GMT_P00("GMT+00:00"),
        GMT_P01("GMT+01:00"),
        GMT_P02("GMT+02:00"),
        GMT_P03("GMT+03:00"),
        GMT_P04("GMT+04:00"),
        GMT_P05("GMT+05:00"),
        GMT_P06("GMT+06:00"),
        GMT_P07("GMT+07:00"),
        GMT_P08("GMT+08:00"),
        GMT_P09("GMT+09:00"),
        GMT_P10("GMT+10:00"),
        GMT_P11("GMT+11:00"),
        GMT_P12("GMT+12:00"),
        UTC("UTC"),
        ASIA_TAIPEI("Asia/Taipei"),
        ASIA_TOKYO("Asia/Tokyo"),
        ASIA_SHANGHAI("Asia/Shanghai"),
        ASIA_HONG_KONG("Asia/Hong_Kong"),
        AMERICA_NEW_YORK("America/New_York"),
        AMERICA_CHICAGO("America/Chicago"),
        AMERICA_LOS_ANGELES("America/Los_Angeles"),
        EUROPE_LONDON("Europe/London");

        private final String value;

        Timezones(String value) {
            this.value = value;
        }

        /**
         * 快速轉換為 Java ZoneId
         */
        public ZoneId toZoneId() {
            return ZoneId.of(this.value);
        }
    }

    public enum DatabaseType {
        SQLITE, POSTGRESQL
    }

    public enum ParamType {
        STATIC_LIST, NUMBER_RANGE, TIME_RANGE
    }

    public enum LastUpdateMode {
        NONE, FIXED, USE_PARAM
    }

    public enum UpdateIntervalMode {
        NONE, FIXED, USE_PARAM
    }

    public enum TimeUnit {
        YEAR, MONTH, WEEK, DAY, HOUR, MINUTE, SECOND, MILLI_SECOND
    }

    public enum EndTimeType {
        FIXED, // 固定時間
        CURRENT_DATE, // 執行當天的此刻
        END_CURRENT_YEAR, // 當年的最後一刻 (例如 2026-12-31 23:59:59)
        RELATIVE_OFFSET // 相對偏移 (當前時間 +- 某個時間量)
    }

    /** 本機排程任務類型（存於 local DB 的 local_scheduled_task）。 */
    public enum LocalScheduledTaskType {
        DISK_REFRESH, // 刷新 disk 表的容量資訊
        SQLITE_BACKUP // 以 VACUUM INTO 備份 SQLite
    }

    /** 排程任務執行狀態。 */
    public enum ScheduledTaskStatus {
        RUNNING, SUCCESS, FAILED, SKIPPED
    }

    /** 排程方式。 */
    public enum ScheduleType {
        NONE, // 不排程，只能手動或啟動時執行
        ONCE, // 儲存後延遲 interval_value interval_unit 執行一次，執行後自動停用
        INTERVAL // 從 start_time 起每隔 interval_value interval_unit 執行
    }

    /** 排程任務觸發方式。 */
    public enum ScheduledTaskTriggerType {
        SCHEDULE, // 依排程時間觸發
        STARTUP, // 應用程式啟動時強制執行
        MANUAL // 使用者手動執行
    }

    /** 通知類型。 */
    public enum NotificationType {
        CHALLENGE_REQUIRED, // 請求被網站的驗證頁擋下，需更新 host 憑證
        SPIDER_JOB_FINISHED // 爬蟲背景任務執行結束（成功或失敗）
    }

    /** 爬蟲背景任務類型（存於 local DB 的 spider_job）。 */
    public enum SpiderJobType {
        PAGINATION, // 分頁爬蟲
        DATASET, // 刷新單一 dataset
        DATASET_GROUP, // 刷新群組內所有 all 類型的 dataset
        GROUP_DATASET // 刷新群組資料
    }

    /** 爬蟲背景任務狀態。 */
    public enum SpiderJobStatus {
        QUEUED, RUNNING, SUCCESS, FAILED
    }

    /** 通知嚴重程度。 */
    public enum NotificationSeverity {
        INFO, WARN, ERROR
    }

    /** 通知清單最多回傳的筆數。 */
    public static final int NOTIFICATION_LIST_LIMIT = 200;

    /** SQLITE_BACKUP 的 target_id：備份 local DB 本身。 */
    public static final String SQLITE_BACKUP_TARGET_LOCAL = "LOCAL";
    /** SQLITE_BACKUP 的 target_id：備份執行當下選定的 dynamic DB。 */
    public static final String SQLITE_BACKUP_TARGET_CURRENT = "CURRENT";
    /** 每個本機排程任務保留的執行紀錄筆數。 */
    public static final int LOCAL_SCHEDULED_TASK_LOG_KEEP = 100;
    /** 已結束的爬蟲背景任務保留天數。 */
    public static final int SPIDER_JOB_KEEP_DAYS = 7;
    /** 同時執行的爬蟲背景任務數量，超過的排隊等待。 */
    public static final int SPIDER_JOB_POOL_SIZE = 2;
    /** 執行中的程序更新爬蟲任務 heartbeat_time 的間隔秒數。 */
    public static final int SPIDER_JOB_HEARTBEAT_SECONDS = 30;
    /** 爬蟲任務超過此秒數沒有心跳，視為程序已終止：標為 FAILED 並釋放鎖。 */
    public static final int SPIDER_JOB_STALE_SECONDS = 120;
    /** 爬蟲背景任務的鎖前綴，後面接 spiderPaginationId / datasetName / groupName。 */
    public static final String SPIDER_JOB_LOCK_PAGINATION = "PAGINATION:";
    public static final String SPIDER_JOB_LOCK_DATASET = "DATASET:";
    public static final String SPIDER_JOB_LOCK_GROUP = "GROUP:";
}
