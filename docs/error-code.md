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

代碼清單由 [ErrorCode.java](../src/main/java/com/lsb/listProjectBackend/domain/common/ErrorCode.java) 在啟動時自動寫入 OpenAPI，以 OpenAPI 為準（見 [OpenAPI 給前端 AI 使用](openapi.md)）：

- `components.schemas.ErrorCode`：`enum` 為全部代碼；`description` 為代碼表（code、status、args、預設訊息）。
- `components.schemas.ErrorCode.x-error-codes`：機器可讀的對照，格式為
  `{ "<code>": { "status": 404, "args": ["spiderId"], "defaultMessage": "找不到爬蟲配置: {spiderId}" } }`。
  前端可依此產生翻譯檔的 key 與佔位符。
- `components.schemas.ErrorResponse`：本文件「回應欄位」的結構，`code` 引用 `ErrorCode`。
- 每個 API 的 `4XX` 回應引用 `components.responses.ErrorResponse`（`application/problem+json`）。

args 取自預設訊息的 `{參數}` 佔位符，再加上 `ErrorCode` 宣告的 `extraArgs`（不出現在訊息中、但會傳給前端的參數）。

### 補充說明

- 每支 API 會丟出哪些代碼未逐一標註，OpenAPI 只列出全部代碼。
- `SPIDER_PAGINATION_*` 多半發生在背景任務中，出現在爬蟲任務的失敗訊息，而非 API 回應（見 [爬蟲背景任務](spider-job.md)）。
- `DATASET_REFRESH_STOPPED`、`GROUP_DATASET_API_INCOMPLETE` 只出現在背景任務的失敗訊息，不會是 API 回應。
- `SPIDER_JOB_ACTIVE` 出現在切換 dynamic DB 等需要沒有任務進行中的操作；`SPIDER_JOB_CONFLICT` 出現在送出任務時與進行中任務的鎖衝突；`SPIDER_JOB_BATCH_CONFLICT` 出現在同一批送出的任務彼此的鎖重複。
- `SPIDER_JOB_ACTIVE.args.jobs`、`SPIDER_JOB_CONFLICT.args.jobs`、`SPIDER_JOB_BATCH_CONFLICT.args.jobs`、`SQLITE_BACKUP_FIXED_TARGET_INVALID.args.allowed` 為字串陣列；`SPIDER_JOB_ACTIVE.args.count` 為數字。
- `CHALLENGE_REQUIRED` 為 HTTP 428，見 [Host 憑證與驗證通知](host-credential.md)。
- `DATABASE_CONFIG_NOT_FOUND` 為排程參數錯誤，回傳 400 而非 404。
- `GENERIC` 的狀態碼依呼叫端，OpenAPI 顯示的 400 為預設值。

## 新增錯誤代碼

1. 在 `ErrorCode` 對應 feature 的區塊新增一行：狀態碼與中文預設訊息，佔位符寫成 `{參數名}`；會傳給前端但不放進訊息的參數，接在後面當 `extraArgs`。
2. 丟出 `new LsbException(ErrorCode.XXX, "參數名", 值)`（單一參數，值可為 null），或 `new LsbException(ErrorCode.XXX, Map.of(...))`（多個參數；值可能為 null 時改用 `LinkedHashMap`）。清單類參數傳 `List`，不要先串成字串。
3. 只有呼叫端需要以 `catch` 區分這種錯誤時，才另外繼承 `LsbException` 寫子類別（如 `ChallengeRequiredException`）。
4. 重啟後 OpenAPI 即包含新代碼；通知前端補上翻譯。代碼有特殊行為時，補充到本文件的「補充說明」。
