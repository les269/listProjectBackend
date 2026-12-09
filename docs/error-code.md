# 錯誤回應與錯誤代碼

後端所有業務錯誤都以 [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) ProblemDetail 回傳（`Content-Type: application/problem+json`）。
後端只回傳錯誤代碼與參數，不依語系翻譯；**翻譯由前端依 `code` 查翻譯檔，並代入 `args`**。

- 代碼定義：[ErrorCode.java](../src/main/java/com/lsb/listProjectBackend/domain/common/ErrorCode.java)
- 例外類別：[LsbException.java](../src/main/java/com/lsb/listProjectBackend/domain/common/LsbException.java)
- 轉換為回應：[GlobalDefaultExceptionHandler.java](../src/main/java/com/lsb/listProjectBackend/config/GlobalDefaultExceptionHandler.java)

## 回應欄位

| 欄位 | 型別 | 說明 |
| --- | --- | --- |
| `type` | string | 固定為 `about:blank` |
| `title` | string | HTTP 狀態的英文名稱，例如 `Not Found` |
| `status` | number | HTTP 狀態碼，由代碼決定 |
| `detail` | string | 後端預設訊息（中文），參數已代入；前端缺翻譯時使用 |
| `instance` | string | 請求路徑 |
| `code` | string | 錯誤代碼，前端以此查翻譯 |
| `args` | object | 佔位符參數；沒有參數時為 `{}` |

前端在 Angular 中由 `HttpErrorResponse.error` 取得此物件。

## 範例

找不到資料：

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "檔案不存在: D:\\video\\a.mp4",
  "instance": "/list-project-backend/api/file/delete",
  "code": "FILE_NOT_FOUND",
  "args": { "path": "D:\\video\\a.mp4" }
}
```

陣列參數（`detail` 以「、」串接，`args` 保留陣列）：

```json
{
  "status": 409,
  "title": "Conflict",
  "detail": "已有進行中的爬蟲任務: 刷新群組 anime、刷新資料集 movie",
  "code": "SPIDER_JOB_CONFLICT",
  "args": { "jobs": ["刷新群組 anime", "刷新資料集 movie"] }
}
```

沒有參數：

```json
{ "status": 400, "detail": "搜尋書籤名稱不可為空", "code": "SEARCH_BOOKMARK_NAME_REQUIRED", "args": {} }
```

## 前端處理方式

1. 以 `error.<code>` 之類的 key 查翻譯檔，佔位符名稱與 `args` 的欄位名稱相同，例如：
   ```json
   { "error": { "FILE_NOT_FOUND": "File not found: {{path}}" } }
   ```
2. 查不到翻譯時顯示 `detail`。
3. 陣列參數（`jobs`、`allowed`）需先由前端依語系串成字串再代入。
4. 參數值可能為 `null`（例如 `SPIDER_PAGINATION_MISSING_DATA_ID` 的 `itemIdPath`）。
5. `jobs`、`description` 的內容是爬蟲任務的描述，目前由後端以中文產生，無法翻譯。

## 特殊代碼

- `GENERIC`：尚未分配專屬代碼的舊寫法（`new LsbException("訊息")`），狀態碼依呼叫端；原文放在 `args.detail`。目前只剩測試用的 `TestController` 使用。
- `INVALID_ARGUMENT`：未被攔截的 `IllegalArgumentException`（工具類與底層驗證）一律轉為此代碼，原文放在 `args.detail`，原文多為英文。
- `EXTRACTION_FAILED`：抽取時的非預期錯誤，原文放在 `args.detail`。

## 代碼清單

`—` 表示沒有參數。

### 通用

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `GENERIC` | 依呼叫端（預設 400） | `detail` | `{detail}` |
| `INVALID_ARGUMENT` | 400 | `detail` | 參數錯誤: `{detail}` |

### spider

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `SPIDER_NOT_FOUND` | 404 | `spiderId` | 找不到爬蟲配置 |
| `SPIDER_PRIME_KEY_NOT_SUPPORTED` | 400 | `spiderId` | 該爬蟲無法使用主鍵進行爬蟲 |
| `EXTRACTION_MODE_UNSUPPORTED` | 400 | `mode`（enum 名稱） | 未知的抽取模式 |
| `EXTRACTION_FAILED` | 400 | `detail` | 抽取失敗 |
| `CHALLENGE_REQUIRED` | 428 | `host`, `url` | `{host}` 需要驗證，請更新該 host 的憑證（見 [Host 憑證與驗證通知](host-credential.md)） |

### spider pagination

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `SPIDER_PAGINATION_NOT_FOUND` | 404 | `spiderPaginationId` | 找不到分頁爬蟲 |
| `SPIDER_PAGINATION_CONFIG_INCOMPLETE` | 400 | — | 分頁爬蟲需要 groupIdTemplate、startUrl、itemRuleKey、抽取模式與抽取規則 |
| `SPIDER_PAGINATION_ITEM_RULE_NOT_FOUND` | 400 | `itemRuleKey` | 抽取規則中找不到 itemRuleKey |
| `SPIDER_PAGINATION_GROUP_NOT_GENERATED` | 400 | `groupId` | 參數組合已變更，不再產生 groupId |
| `SPIDER_PAGINATION_REPEATED_URL` | 400 | `groupId`, `url` | 群組的分頁網址重複 |
| `SPIDER_PAGINATION_MULTIPLE_NEXT_URL` | 400 | `nextPageUrlKey`, `url` | 擷取到多個下一頁網址 |
| `SPIDER_PAGINATION_MISSING_DATA_ID` | 400 | `itemIdPath`（可能為 null）, `itemRuleKey`, `url` | 沒有 dataId |

分頁爬蟲在背景任務執行，這些錯誤多半出現在爬蟲任務的失敗訊息，而非 API 回應（見 [爬蟲背景任務](spider-job.md)）。

### spider job

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `SPIDER_JOB_NOT_FOUND` | 404 | `jobId` | 找不到爬蟲任務 |
| `SPIDER_JOB_ALREADY_FINISHED` | 400 | `jobId`, `description` | 爬蟲任務已結束 |
| `SPIDER_JOB_ACTIVE` | 409 | `count`（number）, `jobs`（string[]） | 有 N 個爬蟲任務進行中，請等待完成後再操作 |
| `SPIDER_JOB_CONFLICT` | 409 | `jobs`（string[]） | 已有進行中的爬蟲任務 |

`SPIDER_JOB_ACTIVE` 出現在切換 dynamic DB 等需要沒有任務進行中的操作；`SPIDER_JOB_CONFLICT` 出現在送出任務時與進行中任務的鎖衝突。

### dataset

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `DATASET_NOT_FOUND` | 404 | `datasetName` | 找不到資料集 |
| `GROUP_DATASET_NOT_FOUND` | 404 | `groupName` | 找不到群組 |

### theme

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `THEME_NOT_FOUND` | 404 | `headerId` | 找不到主題 |
| `THEME_ALREADY_EXISTS` | 409 | `headerId` | 主題已存在 |
| `THEME_ITEM_COPY_FIELDS_REQUIRED` | 400 | — | sourceItemId、targetItemId、type 皆不可為空 |
| `THEME_ITEM_NOT_FOUND` | 404 | `itemId` | 找不到 ThemeItem |
| `THEME_ITEM_ALREADY_EXISTS` | 400 | `itemId` | ThemeItem 已存在 |

### search bookmark

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `SEARCH_BOOKMARK_NOT_FOUND` | 404 | `id` | 找不到搜尋書籤 |
| `SEARCH_BOOKMARK_ID_REQUIRED` | 400 | — | 搜尋書籤 ID 不可為空 |
| `SEARCH_BOOKMARK_NAME_REQUIRED` | 400 | — | 搜尋書籤名稱不可為空 |
| `SEARCH_BOOKMARK_VALUE_REQUIRED` | 400 | — | 搜尋書籤值不可為空 |
| `SEARCH_BOOKMARK_ORDER_REQUIRED` | 400 | — | 搜尋書籤排序內容不可為空 |
| `SEARCH_BOOKMARK_ORDER_DUPLICATED` | 400 | — | 搜尋書籤排序的值不可為 null 且不可重複 |
| `SEARCH_BOOKMARK_ORDER_MISMATCH` | 400 | — | 搜尋書籤排序必須包含所有值且各一次 |

### 本機排程

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `SCHEDULED_TASK_NOT_FOUND` | 404 | `taskId` | 找不到排程任務 |
| `SCHEDULED_TASK_RUNNING` | 409 | `taskId` | 排程任務執行中，請稍後再試 |
| `SCHEDULED_TASK_TYPE_REQUIRED` | 400 | — | taskType 不可為空 |
| `SCHEDULED_TASK_TYPE_UNSUPPORTED` | 400 | `taskType` | 不支援的排程類型 |
| `SCHEDULE_SETTING_REQUIRED` | 400 | — | 排程設定不可為空 |
| `SCHEDULE_TYPE_REQUIRED` | 400 | — | scheduleType 不可為空 |
| `SCHEDULE_ONCE_INVALID` | 400 | — | ONCE 需要 intervalValue（至少 0）與 intervalUnit |
| `SCHEDULE_INTERVAL_INVALID` | 400 | — | INTERVAL 需要 intervalValue（至少 1）與 intervalUnit |
| `SQLITE_BACKUP_CONFIG_ID_REQUIRED` | 400 | — | SQLITE_BACKUP 需要 params.configId |
| `SQLITE_BACKUP_FIXED_TARGET_INVALID` | 400 | `configId`, `allowed`（string[]） | isFixed 時 configId 只能是允許值 |
| `SQLITE_BACKUP_NOT_SQLITE` | 400 | `configId` | 只支援備份 SQLite 資料庫 |
| `SQLITE_BACKUP_JDBC_URL_INVALID` | 400 | `jdbcUrl` | SQLite JDBC URL 不正確 |
| `DATABASE_CONFIG_NOT_FOUND` | 400 | `configId` | 找不到資料庫設定（排程參數錯誤，故為 400） |

詳見 [本機排程](scheduled-task.md)。

### host credential

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `HOST_REQUIRED` | 400 | — | host 不可為空 |
| `URL_INVALID` | 400 | `url`（可能為 null） | url 格式錯誤 |

### file

| code | status | args | 預設訊息 |
| --- | --- | --- | --- |
| `FILE_NOT_LOCAL` | 400 | `path` | 文件位於非本地磁碟，無法移動到垃圾桶，可能導致直接刪除 |
| `FILE_NOT_FOUND` | 404 | `path` | 檔案不存在 |

## 新增錯誤代碼

1. 在 `ErrorCode` 對應 feature 的區塊新增一行：狀態碼與中文預設訊息，佔位符寫成 `{參數名}`。
2. 丟出 `new LsbException(ErrorCode.XXX, "參數名", 值)`（單一參數，值可為 null），或 `new LsbException(ErrorCode.XXX, Map.of(...))`（多個參數；值可能為 null 時改用 `LinkedHashMap`）。清單類參數傳 `List`，不要先串成字串。
3. 只有呼叫端需要以 `catch` 區分這種錯誤時，才另外繼承 `LsbException` 寫子類別（如 `ChallengeRequiredException`）。
4. 更新本文件的代碼清單，並通知前端補上翻譯。
