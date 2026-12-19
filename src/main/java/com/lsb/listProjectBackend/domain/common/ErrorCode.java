package com.lsb.listProjectBackend.domain.common;

import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 回傳給前端的錯誤代碼。
 * <p>
 * 前端以代碼名稱查翻譯檔，並以 {@link LsbException#getArgs()} 代入佔位符；
 * {@code defaultMessage} 只用於 log 與前端缺翻譯時的 fallback，{@code {key}} 會被同名參數取代。
 * 有傳給前端但不出現在預設訊息中的參數，列在 {@code extraArgs}，OpenAPI 的代碼清單才會完整。
 */
@Getter
public enum ErrorCode {
    /** 尚未轉換為專屬代碼的訊息，原文放在 {@code args.detail}。 */
    GENERIC(HttpStatus.BAD_REQUEST, "{detail}"),
    /** 底層驗證失敗（IllegalArgumentException 等），原文放在 {@code args.detail}。 */
    INVALID_ARGUMENT(HttpStatus.BAD_REQUEST, "參數錯誤: {detail}"),

    // setting
    SYSTEM_TIME_ZONE_INVALID(HttpStatus.BAD_REQUEST, "system_time_zone 必須是 Timezones 的名稱，例如 ASIA_TAIPEI: {value}"),

    // spider
    SPIDER_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到爬蟲配置: {spiderId}"),
    SPIDER_PRIME_KEY_NOT_SUPPORTED(HttpStatus.BAD_REQUEST, "該爬蟲無法使用主鍵進行爬蟲: {spiderId}"),
    EXTRACTION_MODE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "未知的抽取模式: {mode}"),
    /** 抽取時發生非預期錯誤，原文放在 {@code args.detail}。 */
    EXTRACTION_FAILED(HttpStatus.BAD_REQUEST, "抽取失敗: {detail}"),
    CHALLENGE_REQUIRED(HttpStatus.PRECONDITION_REQUIRED, "{host} 需要驗證，請更新該 host 的憑證", "url"),

    // spider pagination
    SPIDER_PAGINATION_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到分頁爬蟲: {spiderPaginationId}"),
    SPIDER_PAGINATION_CONFIG_INCOMPLETE(HttpStatus.BAD_REQUEST,
            "分頁爬蟲需要 groupIdTemplate、startUrl、itemRuleKey、抽取模式與抽取規則"),
    SPIDER_PAGINATION_ITEM_RULE_NOT_FOUND(HttpStatus.BAD_REQUEST, "抽取規則中找不到 itemRuleKey: {itemRuleKey}"),
    SPIDER_PAGINATION_GROUP_NOT_GENERATED(HttpStatus.BAD_REQUEST, "參數組合已變更，不再產生 groupId: {groupId}"),
    SPIDER_PAGINATION_REPEATED_URL(HttpStatus.BAD_REQUEST, "群組 {groupId} 的分頁網址重複: {url}"),
    SPIDER_PAGINATION_MULTIPLE_NEXT_URL(HttpStatus.BAD_REQUEST, "{nextPageUrlKey} 擷取到多個下一頁網址: {url}"),
    SPIDER_PAGINATION_MISSING_DATA_ID(HttpStatus.BAD_REQUEST,
            "{itemRuleKey} 的 {itemIdPath} 沒有 dataId: {url}"),

    // spider job
    SPIDER_JOB_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到爬蟲任務: {jobId}"),
    SPIDER_JOB_ALREADY_FINISHED(HttpStatus.BAD_REQUEST, "爬蟲任務已結束: {description}", "jobId"),
    /** jobs 為進行中任務的 description 陣列。 */
    SPIDER_JOB_ACTIVE(HttpStatus.CONFLICT, "有 {count} 個爬蟲任務進行中，請等待完成後再操作: {jobs}"),
    /** jobs 為鎖衝突任務的 description 陣列。 */
    SPIDER_JOB_CONFLICT(HttpStatus.CONFLICT, "已有進行中的爬蟲任務: {jobs}"),
    /** jobs 為同一批送出、鎖重複的任務 description 陣列。 */
    SPIDER_JOB_BATCH_CONFLICT(HttpStatus.CONFLICT, "同一批任務不能同時執行: {jobs}"),

    // dataset
    DATASET_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到資料集: {datasetName}"),
    GROUP_DATASET_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到群組: {groupName}"),
    /** 只出現在背景任務的失敗訊息；已完成的資料已儲存，主鍵清單見 log。 */
    DATASET_REFRESH_STOPPED(HttpStatus.BAD_GATEWAY,
            "刷新中途停止，成功 {success} 筆、查無資料 {noData} 筆、失敗 {failed} 筆、未執行 {skipped} 筆: {reason}"),
    /** 只出現在背景任務的失敗訊息。 */
    GROUP_DATASET_API_INCOMPLETE(HttpStatus.BAD_GATEWAY, "API 未全部成功，群組資料沒有變更: {detail}"),

    // theme
    THEME_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到主題: {headerId}"),
    THEME_ALREADY_EXISTS(HttpStatus.CONFLICT, "主題已存在: {headerId}"),
    THEME_ITEM_COPY_FIELDS_REQUIRED(HttpStatus.BAD_REQUEST, "sourceItemId、targetItemId、type 皆不可為空"),
    THEME_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到 ThemeItem: {itemId}"),
    THEME_ITEM_ALREADY_EXISTS(HttpStatus.BAD_REQUEST, "ThemeItem 已存在: {itemId}"),

    // search bookmark
    SEARCH_BOOKMARK_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到搜尋書籤: {id}"),
    SEARCH_BOOKMARK_ID_REQUIRED(HttpStatus.BAD_REQUEST, "搜尋書籤 ID 不可為空"),
    SEARCH_BOOKMARK_NAME_REQUIRED(HttpStatus.BAD_REQUEST, "搜尋書籤名稱不可為空"),
    SEARCH_BOOKMARK_VALUE_REQUIRED(HttpStatus.BAD_REQUEST, "搜尋書籤值不可為空"),
    SEARCH_BOOKMARK_ORDER_REQUIRED(HttpStatus.BAD_REQUEST, "搜尋書籤排序內容不可為空"),
    SEARCH_BOOKMARK_ORDER_DUPLICATED(HttpStatus.BAD_REQUEST, "搜尋書籤排序的值不可為 null 且不可重複"),
    SEARCH_BOOKMARK_ORDER_MISMATCH(HttpStatus.BAD_REQUEST, "搜尋書籤排序必須包含所有值且各一次"),
    SEARCH_BOOKMARK_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到搜尋書籤值: {id} / {value}"),
    SEARCH_BOOKMARK_VALUE_DUPLICATED(HttpStatus.CONFLICT, "搜尋書籤已有相同的值: {id} / {value}"),

    // local scheduled task
    SCHEDULED_TASK_NOT_FOUND(HttpStatus.NOT_FOUND, "找不到排程任務: {taskId}"),
    SCHEDULED_TASK_RUNNING(HttpStatus.CONFLICT, "排程任務執行中，請稍後再試: {taskId}"),
    SCHEDULED_TASK_TYPE_REQUIRED(HttpStatus.BAD_REQUEST, "taskType 不可為空"),
    SCHEDULED_TASK_TYPE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "不支援的排程類型: {taskType}"),
    SCHEDULE_SETTING_REQUIRED(HttpStatus.BAD_REQUEST, "排程設定不可為空"),
    SCHEDULE_TYPE_REQUIRED(HttpStatus.BAD_REQUEST, "scheduleType 不可為空"),
    SCHEDULE_ONCE_INVALID(HttpStatus.BAD_REQUEST, "ONCE 需要 intervalValue（至少 0）與 intervalUnit"),
    SCHEDULE_INTERVAL_INVALID(HttpStatus.BAD_REQUEST, "INTERVAL 需要 intervalValue（至少 1）與 intervalUnit"),
    SQLITE_BACKUP_CONFIG_ID_REQUIRED(HttpStatus.BAD_REQUEST, "SQLITE_BACKUP 需要 params.configId"),
    /** allowed 為允許值陣列。 */
    SQLITE_BACKUP_FIXED_TARGET_INVALID(HttpStatus.BAD_REQUEST, "isFixed 時 configId 只能是 {allowed}: {configId}"),
    SQLITE_BACKUP_NOT_SQLITE(HttpStatus.BAD_REQUEST, "只支援備份 SQLite 資料庫: {configId}"),
    SQLITE_BACKUP_JDBC_URL_INVALID(HttpStatus.BAD_REQUEST, "SQLite JDBC URL 不正確: {jdbcUrl}"),
    /** 排程參數指向不存在的設定，屬於請求內容錯誤，維持 400。 */
    DATABASE_CONFIG_NOT_FOUND(HttpStatus.BAD_REQUEST, "找不到資料庫設定: {configId}"),

    // host credential
    HOST_REQUIRED(HttpStatus.BAD_REQUEST, "host 不可為空"),
    URL_INVALID(HttpStatus.BAD_REQUEST, "url 格式錯誤: {url}"),

    // file
    FILE_NOT_LOCAL(HttpStatus.BAD_REQUEST, "文件位於非本地磁碟，無法移動到垃圾桶，可能導致直接刪除: {path}"),
    FILE_NOT_FOUND(HttpStatus.NOT_FOUND, "檔案不存在: {path}");

    private final HttpStatus status;
    private final String defaultMessage;
    private final List<String> extraArgs;

    ErrorCode(HttpStatus status, String defaultMessage, String... extraArgs) {
        this.status = status;
        this.defaultMessage = defaultMessage;
        this.extraArgs = List.of(extraArgs);
    }

    /** 傳給前端的參數名稱：預設訊息的佔位符，依出現順序，再接上 extraArgs。 */
    public List<String> getArgNames() {
        // enum 常數建構時 static 欄位尚未初始化，Pattern 只能在這裡建立
        Matcher matcher = Pattern.compile("\\{(\\w+)}").matcher(defaultMessage);
        List<String> names = new ArrayList<>();
        while (matcher.find()) {
            if (!names.contains(matcher.group(1))) {
                names.add(matcher.group(1));
            }
        }
        names.addAll(extraArgs);
        return names;
    }
}
