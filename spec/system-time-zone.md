# 系統時區與 API 時間格式規格

## 背景

目前時間的處理方式：

- JVM 預設時區固定為 `Asia/Taipei`（`Global.SERVER_TIME_ZONE`，`ListProjectBackendApplication` 啟動時設定）。
- DB 存的 `LocalDateTime` 是伺服器時區的當地時間。
- 所有 TO 的時間欄位都是 `LocalDateTime`，回傳給前端的字串不帶 offset，例如 `2026-12-12T09:30:00`。
- 排程的 `timeZone` 留空時使用伺服器時區。

這會造成以下問題：

1. **前端無法正確換算**：不帶 offset 的字串，前端（`new Date()`、Angular `DatePipe`）會當成瀏覽器的當地時間。現在沒出問題只是因為瀏覽器和伺服器剛好都在台灣。
2. **同一個 TO 混用兩種時區**：`LocalScheduledTaskTO` 的 `startTime`、`nextRunTime` 是任務 `timeZone` 的當地時間，`lastRunTime`、`createdTime` 卻是伺服器時區，光看欄位分辨不出來。
3. **伺服器時區同時代表「技術上的儲存時區」和「使用者所在的時區」**，兩件事綁在一起。

## 目標

- 後端內部（DB 儲存、計算）一律使用 UTC。
- API 的時間點一律使用 UTC，字串帶 `Z`。
- 和「人」有關的時間（排程預設時區、前端顯示、爬蟲的「今天」）統一使用一個設定：`system_time_zone`。
- 使用者輸入的牆上時間（例如排程的 `startTime`）維持當地時間，不換算。

## 名詞

| 名詞 | 意義 | 例子 |
| --- | --- | --- |
| 時間點 | 一個確定的瞬間，與時區無關 | `createdTime`、`lastRunTime`、`nextRunTime` |
| 牆上時間 | 使用者設定的「當地幾點」，要搭配時區才有意義 | 排程的 `startTime`、爬蟲分頁參數的 `startTime` |
| 日期 | 某一天，不是某個時刻 | 交易日、`yyyy-MM-dd` 的爬蟲結果 |

## 規則總表

| 項目 | 時區 | 格式 |
| --- | --- | --- |
| JVM 預設時區 | UTC | — |
| DB 儲存的時間點 | UTC | entity 是 `LocalDateTime`（代表 UTC）；SQLite 實際存 epoch 毫秒 |
| API 回傳／接收的時間點 | UTC | `Instant`，字串帶 `Z`，例如 `2026-12-12T01:30:00Z` |
| 排程 `startTime` | 任務的 `timeZone`；留空時用 `system_time_zone` | `LocalDateTime`，不帶 offset |
| 爬蟲設定裡的牆上時間 | `system_time_zone` | `LocalDateTime`，不帶 offset |
| 前端顯示時間點 | `system_time_zone` | 由前端換算 |
| 只有日期的值、爬蟲輸出的字串 | 不換算 | 原樣 |

## 調整內容

### 1. 伺服器時區改為 UTC

- `Global.SERVER_TIME_ZONE` 改為 `"UTC"`，`ListProjectBackendApplication` 照舊在啟動時 `TimeZone.setDefault`。
- 所有 `LocalDateTime.now()` 會變成 UTC，這些值屬於時間點，存進 DB 正好符合「DB 存 UTC」的規則：
  - `@CreationTimestamp`／`@UpdateTimestamp`
  - `SpiderJobServiceImpl`、`NotificationServiceImpl`、`DiskServiceImpl`、`LocalScheduledTaskServiceImpl.createLog` 等
- PostgreSQL 的 `DEFAULT CURRENT_TIMESTAMP` 會依連線的 session 時區產生，pgjdbc 會用 JVM 預設時區設定 session，所以也會是 UTC。SQLite 的 `CURRENT_TIMESTAMP` 本來就是 UTC。
- `ConsoleLogAppender` 改為直接保留 `Instant`（見第 4 點）。

**例外：下列地方的 `now` 代表「使用者的今天／現在」，不是時間點，必須改用 `system_time_zone`**：

- `SpiderPaginationParameterService`：`CURRENT_DATE`、`END_CURRENT_YEAR`、`RELATIVE_OFFSET` 的 `now`。否則台灣時間 00:00～08:00 之間，「今天」會是前一天。
- `SpiderPaginationUpdatePolicy`：截止時間（`lastUpdateDate`、`USE_PARAM` 解析出的時間）是牆上時間，要和 `system_time_zone` 的現在比較。`lastSuccessTime` 從 DB 讀出的是 UTC，計算前要先轉成 `system_time_zone` 的當地時間，整個判斷都在同一個時區內進行。
- `SqliteBackupTaskHandler`：備份檔名的時間戳記是給人看的，使用 `system_time_zone`。

這些地方要用 `LocalDateTime.now(systemZone)`，不可以用無參數的 `LocalDateTime.now()`。

### 2. 新增 setting：`system_time_zone`

- 存在 local DB 的 `setting` 表，`name = "system_time_zone"`，`value` 是 `Global.Timezones` 的 enum 名稱，例如 `ASIA_TAIPEI`。
- `Global` 新增常數 `SYSTEM_TIME_ZONE_SETTING_NAME = "system_time_zone"`。
- **預設值**：`DatabaseStartupInitializer` 仿照 `current_dynamic_database`，啟動時如果沒有這筆就寫入 `UTC`。既有環境由這次的一次性 migration 寫入 `ASIA_TAIPEI`（見「既有資料」），所以既有排程的行為不變。
- **讀取**：`SettingService` 新增 `Global.Timezones getSystemTimeZone()`。資料不存在、為空或不是合法的 enum 名稱時，回傳 `UTC` 並記 warn log，不拋例外，避免排程整個停擺。
- **寫入驗證**：透過 `update`／`updateAll` 寫入 `system_time_zone` 時，值必須是合法的 `Global.Timezones` 名稱，否則回傳 400（新增 `ErrorCode`）。`Asia/Taipei` 這種 ZoneId 字串一樣不合法。
- 計算多筆資料時（例如列出所有排程的 `nextRunTime`），在迴圈外讀一次 setting，不可以在迴圈內讀。

### 3. 排程使用 `system_time_zone`

任務的 `timeZone` 保留，**留空時改用 `system_time_zone`**，取代原本的「伺服器時區」。

- `LocalScheduleCalculator.resolveZone(Global.Timezones timeZone)` 改為 `resolveZone(Global.Timezones taskTimeZone, Global.Timezones systemTimeZone)`：任務有設定就用任務的，沒有就用系統的。不再使用 `ZoneId.systemDefault()`。
- 所有呼叫端（`LocalScheduledTaskServiceImpl`、`LocalScheduledTaskManager.reschedule`、預覽）都要傳入 `system_time_zone`，由 service 在進入點讀一次後往下傳。
- **修改 `system_time_zone` 後要重新排程**：
  - `SettingServiceImpl` 在 `system_time_zone` 的值有改變時，發布 Spring event（例如 `SystemTimeZoneChangedEvent`）。
  - `LocalScheduledTaskServiceImpl` 監聽這個 event，重新排程所有啟用中且 `timeZone` 為空的任務。
  - 使用 event 而不是讓 `SettingServiceImpl` 直接注入排程 service，是因為排程 service 需要依賴 `SettingService` 來讀時區，直接注入會形成循環依賴。
- **行為**：改 `system_time_zone` 時，`timeZone` 為空的任務會用新時區重新解讀 `startTime`，實際執行的時間點會改變。這和目前「修改任務的 `timeZone`」的規則一致。

### 4. TO 的時間欄位改為 `Instant`

時間點欄位從 `LocalDateTime` 改為 `Instant`。Jackson 會輸出 `2026-12-12T01:30:00Z`，接收時也只接受帶 `Z` 或 offset 的字串，不帶 offset 的字串會回傳 400。

**改為 `Instant` 的欄位**：

| TO | 欄位 |
| --- | --- |
| 所有 TO | `createdTime`、`updatedTime`、`createTime`、`updateDate` |
| `LocalScheduledTaskTO` | `lastRunTime`、`nextRunTime` |
| `LocalScheduledTaskLogTO` | `startTime`、`endTime` |
| `LocalSchedulePreviewTO` | 預覽的執行時間清單 |
| `SpiderJobTO` | `startTime`、`endTime` |
| `SpiderPaginationDataTO` | `lastSuccessTime` |
| `SpiderPaginationParamPreviewTO` | `lastSuccessTime`、`nextUpdateTime` |
| `NotificationTO` | `readTime` |
| `ConsoleLogTO` | `time` |

接收時間點的 API 參數也一併改為 `Instant`，例如通知的 `before`。

**維持 `LocalDateTime` 的欄位（牆上時間）**：

| 位置 | 欄位 |
| --- | --- |
| `LocalScheduledTaskTO`、`LocalSchedulePreviewReqTO` | `startTime` |
| 爬蟲設定 JSON（`ParamSetting`、`EndTimeConfig`、`UpdateControl`） | `startTime`、`endTime`、`lastUpdateDate` |

**轉換方式**：

- entity 維持 `LocalDateTime`，DB 不改 schema。
- 時間點：新增共用的 MapStruct 轉換方法，`LocalDateTime ↔ Instant` 一律用 UTC。放在 `SpringAndIgnoreUnmappedMapperConfig` 的 `uses`，所有 mapper 自動套用。
- `nextRunTime`、預覽時間：計算結果是任務時區的 `ZonedDateTime`，直接 `toInstant()`，不經過 `LocalDateTime`。
- `LocalSchedulePreviewTO` 保留 `timeZone`（實際使用的 ZoneId），前端如果要用任務的時區顯示，可以拿來換算。

### 5. 不受影響的部分

- `TIME_FORMAT`、`CURRENT_TIME` pipeline：時區由 pipeline 設定決定，與伺服器時區無關。
- dataset 裡爬蟲產生的時間字串：API 原樣回傳，不換算。
- `theme` 的 `updateTime`（epoch 毫秒）：本來就與時區無關。

## 既有資料

這次由 Claude 寫一次性的 migration 腳本並執行（擁有者已備份）。腳本放在 scratchpad，**不放進 repo**，程式也不做啟動時的自動轉換。

### SQLite 的儲存方式

實作時確認了實際的儲存格式，原本「時間點全部減 8 小時」的規劃是錯的：

- Hibernate 7 寫入 `LocalDateTime` 時用 `Timestamp.valueOf(localDateTime)`（依 JVM 時區），讀取時用 `getTimestamp(...).toLocalDateTime()`（依 JVM 時區）。
- sqlite-jdbc 把 `Timestamp` 存成 **epoch 毫秒**（INTEGER）。

所以 SQLite 裡的時間點本來就是正確的瞬間，與 JVM 時區無關。JVM 從台灣改成 UTC 後，同一個 epoch 讀出來就是 UTC 的 `LocalDateTime`，**不需要修改**。

會出問題的只有牆上時間：舊版用台灣時區把「18:31」換成 epoch，新版用 UTC 讀回來會變成「10:31」。

### 要處理的內容

local DB（`%APPDATA%\listProjectData\local.sqlite`）：

- `local_scheduled_task.start_time`：加 8 小時（28,800,000 毫秒），讓新版讀出的當地時間與原本相同。與任務的 `time_zone` 無關，因為舊版一律用 JVM 時區（台灣，固定 +8）換算。
- `setting` 新增 `system_time_zone = ASIA_TAIPEI`，讓沒有設定時區的排程維持台灣時間。

不需要處理：

- 所有 dynamic DB（目前都是 SQLite）：只有時間點，沒有牆上時間欄位。
- 爬蟲設定 JSON 裡的時間（`ParamSetting`、`EndTimeConfig`、`UpdateControl`）：以字串存在 JSON 中，與 JVM 時區無關。
- dataset 資料：爬蟲輸出的字串。

**PostgreSQL**：`TIMESTAMP`（不含時區）由 pgjdbc 存成 JVM 時區的牆上時間，因此時間點欄位要減 8 小時，牆上時間欄位不用動，與 SQLite 剛好相反。目前沒有使用 PostgreSQL 的 dynamic DB，這次不處理。

### 執行方式

- **只能執行一次**：腳本先檢查 `setting` 是否已經有 `system_time_zone`，有的話視為已執行過，直接中止。
- 在同一個交易內完成，任何一步失敗就全部 rollback。
- **執行時機**：新版本測試通過後，依序是結束排程工作 → 執行 migration → 部署並啟動新版本。不能提前執行，否則舊版本會把 `start_time` 讀成晚 8 小時；也不能在新版本啟動後執行，否則新版本啟動時會先寫入 `system_time_zone = UTC`，腳本會判定已執行過而中止。
- 測試區和正式區共用 local DB。migration 之後如果還有舊版的測試區在跑，它看到的排程 `startTime` 會晚 8 小時；測試區不負責排程，只影響畫面顯示。

## 前端影響

前端在 [list-project-angular](https://github.com/les269/list-project-angular)：

- **讀取**：字串帶 `Z` 或 `±hh:mm` 的值是時間點，用 `system_time_zone` 換算後顯示。不帶 offset 的值（牆上時間、日期、爬蟲字串）照原樣顯示。建議統一使用一個 pipe 處理。
- **送出**：時間點一律送 UTC 加上 `Z`（`Date.prototype.toISOString()`）。排程的 `startTime` 照原樣送當地時間，不帶 offset。
- **`system_time_zone` 的取得**：啟動時從 `/api/setting` 讀取，修改後重新載入。
- **`Global.Timezones` 轉換成 `Intl` 的時區**：前端要維護一份對照表。
  - 地區時區：直接用 IANA 名稱，例如 `ASIA_TAIPEI` → `Asia/Taipei`。
  - `GMT_*`：`Intl` 不接受 `GMT+08:00`，要轉成 `Etc/GMT-8`。**注意 `Etc/GMT` 的正負號和一般寫法相反**，`GMT_P08` 對應 `Etc/GMT-8`。
- **設定畫面**：新增 `system_time_zone` 下拉選單，並提示「修改後，沒有設定時區的排程，實際執行時間會改變」。
- 排程的 `timeZone` 下拉選單，空值的說明從「伺服器時區」改為「系統時區」。

## 測試

測試不可以依賴 JVM 預設時區或執行測試的機器時區。

- `LocalScheduleCalculatorTest`：`resolveZone` 的兩個參數組合；`system_time_zone` 為 `AMERICA_NEW_YORK` 時，留空的任務會依夏令時間調整。
- `SettingServiceImpl`：
  - 寫入不合法的 `system_time_zone` 回傳 400。
  - 值有改變時發布 event，值沒變時不發布。
  - `getSystemTimeZone()` 在資料不存在或不合法時回傳 `UTC`。
- 排程 service：收到 event 後只重新排程 `timeZone` 為空的啟用任務。
- `SpiderPaginationParameterService`：在 UTC 的前一天、台灣的當天（例如 UTC `2026-12-11T20:00Z`），`CURRENT_DATE` 要得到台灣的 `2026-12-12`。
- `SpiderPaginationUpdatePolicy`：`lastSuccessTime`（UTC）與牆上時間的截止時間比較正確。
- Mapper：`LocalDateTime`（UTC）↔ `Instant` 的轉換；`nextRunTime` 用 `toInstant()` 輸出。
- Controller／序列化：時間點輸出帶 `Z`；接收不帶 offset 的時間點回傳 400。

## 需要同步更新的文件

- `docs/scheduled-task.md`：「時區」段落。留空改為系統時區；`nextRunTime`、預覽時間、執行紀錄時間改為 UTC `Instant`；`startTime` 維持當地時間。
- `docs/spider-pagination.md`：`CURRENT_DATE` 等「現在」使用 `system_time_zone`。
- `docs/api-reference.md`：時間欄位格式改為 UTC `Instant`。
- 新增 `docs/time-zone.md`：本規格的「名詞」與「規則總表」，作為前後端共同的約定。
- `local.sql`：`local_scheduled_task.start_time` 的註解改為「`time_zone` 的當地時間，為空時用 `system_time_zone`」。
- `CLAUDE.md`：補一行「時間點一律 UTC `Instant`，牆上時間用 `LocalDateTime`，見 `docs/time-zone.md`」。
