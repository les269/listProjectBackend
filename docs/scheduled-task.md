# 本機排程任務

本機排程任務存放在 local DB，處理系統層級的定時工作。目前支援兩種類型：

- `DISK_REFRESH`：刷新磁碟容量資訊。
- `SQLITE_BACKUP`：備份 SQLite 資料庫。

切換 dynamic DB 不影響這些任務。API 清單見 [API 參考文件](api-reference.md#schedule)。

## 前端使用方式

排程不集中在 setting 頁設定，而是在各功能頁就地設定：

| 頁面 | taskType | 目標 |
| --- | --- | --- |
| Disk 頁 | `DISK_REFRESH` | 不帶 |
| Database Config 頁 | `SQLITE_BACKUP` | `params.configId` + `params.isFixed`，不使用 `targetId`，見 [SQLITE_BACKUP](#sqlite_backup) |

1. 進入頁面時取得排程：
   - Disk 頁：呼叫 `GET /api/local-scheduled-task/by-target?taskType=DISK_REFRESH`。
   - Database Config 頁：`SQLITE_BACKUP` 不使用 `targetId`，請呼叫 `GET /api/local-scheduled-task/all`，再依 `taskType` 與 `params.configId` 篩選。
2. 使用者編輯排程時，呼叫 `POST /api/local-scheduled-task/schedule/preview` 驗證設定，並顯示說明文字與接下來的執行時間。
3. 儲存時呼叫 `POST /api/local-scheduled-task/update`。`taskId` 留空表示新增，後端會產生 UUID；帶入既有 `taskId` 表示修改。儲存後立即生效，不需要重新啟動。
4. 「立即執行」呼叫 `POST /api/local-scheduled-task/run?taskId=`，「執行紀錄」呼叫 `GET /api/local-scheduled-task/logs?taskId=`。

## 排程方式

| scheduleType | intervalValue + intervalUnit | startTime |
| --- | --- | --- |
| `NONE` | 不使用 | 不使用。只能手動執行或啟動時執行 |
| `ONCE` | 延遲多久後執行，可為 0 | 後端在儲存時計算：儲存時間 + 延遲，前端傳入值會被忽略 |
| `INTERVAL` | 每隔多久執行一次，至少 1 | 第一次執行時間，留空為儲存當下 |

`intervalUnit` 使用 `Global.TimeUnit`：`YEAR`、`MONTH`、`WEEK`、`DAY`、`HOUR`、`MINUTE`、`SECOND`、`MILLI_SECOND`。

### INTERVAL 的計算方式

```
第 k 次執行時間 = startTime + k × (intervalValue intervalUnit)
```

排程取晚於現在的最近一次。執行時間永遠對齊 `startTime`，不會因為重啟或執行耗時而漂移。

| 需求 | intervalValue | intervalUnit | startTime |
| --- | --- | --- | --- |
| 每天 18:30 | 1 | DAY | 2026-12-01T18:30:00 |
| 每週二 18:30 | 1 | WEEK | 2026-12-01T18:30:00（週二） |
| 每月 5 號 18:30 | 1 | MONTH | 2026-12-05T18:30:00 |
| 每 2 小時的第 30 分 | 2 | HOUR | 2026-12-01T18:30:00 |

單位分成兩類計算：

- **固定長度**（毫秒、秒、分、時）：直接加上精確的時間長度。
- **曆法**（日、週、月、年）：用 `ZonedDateTime` 的曆法加法，當地時刻固定。在有日光節約時間的時區，18:30 仍然是當地 18:30。

**月底與閏日**：每次都從 `startTime` 重新計算第 k 次，不從上一次往後加，所以月底夾日不會累積。

- 1/31 每月 → 2/28、3/31、4/30、5/31，等同每月最後一天。
- 2/29 每年 → 平年 2/28，閏年 2/29。

### ONCE

- 儲存時計算執行時間。如果只修改備註等其他欄位，而延遲設定與時區不變、任務也仍啟用，會沿用原本的執行時間，不會因此延後。
- 修改延遲設定，或把已停用的 ONCE 重新啟用時，會以新的儲存時間重新計算執行時間。
- 以排程或啟動觸發執行後，**不論成功或失敗都會自動停用**。手動執行不算數，不會停用。
- 執行時間到了而 app 沒有在跑，下次啟動時會立即補跑。

## 啟動時強制執行與停用的優先順序

`forceRunOnStartup = true` 時，應用程式啟動後會立即非同步執行一次，之後照原本的排程繼續。

**`enabled` 優先**：停用中的任務不會被載入，所以不排程、不在啟動時執行、不補跑，只能手動執行。

| enabled | forceRunOnStartup | 排程觸發 | 啟動時執行 | ONCE 補跑 | 手動執行 |
| --- | --- | --- | --- | --- | --- |
| true | true | ✅ | ✅ | ✅ | ✅ |
| true | false | ✅ | ❌ | ✅ | ✅ |
| false | true | ❌ | ❌ | ❌ | ✅ |
| false | false | ❌ | ❌ | ❌ | ✅ |

ONCE 搭配 `forceRunOnStartup = true` 時，啟動時的那次執行就算是這一次，執行後停用，原本的時間不再執行。

任務在排程之後才被停用時，執行前會重新讀取任務，發現已停用就略過，也不會寫入紀錄。

## 時區

`timeZone` 使用 `Global.Timezones`，DB 存 enum 名稱，計算時透過 `toZoneId()` 轉成 ZoneId。有兩類選項：

- 固定偏移：`GMT_M12` ~ `GMT_P12`，轉成 `GMT+08:00` 這類時區，沒有夏令時間。
- 地區時區：`UTC`、`ASIA_TAIPEI`、`ASIA_TOKYO`、`ASIA_SHANGHAI`、`ASIA_HONG_KONG`、`AMERICA_NEW_YORK`、`AMERICA_CHICAGO`、`AMERICA_LOS_ANGELES`、`EUROPE_LONDON`，轉成 `America/New_York` 這類 IANA 時區，會依夏令時間自動調整。

- **留空**：使用系統時區（`setting.system_time_zone`），每次操作時重新讀取。系統時區不存在或不合法時使用 `UTC`。見 [時間與時區約定](time-zone.md)。
- **修改系統時區**：`system_time_zone` 的值改變時，啟用中且 `timeZone` 留空的任務會立即重新排程，`startTime` 改用新的時區解讀，實際執行時間點會跟著改變。有設定 `timeZone` 的任務不受影響。
- **不合法的值**：必須傳 enum 名稱，例如 `ASIA_TAIPEI`。傳 `Asia/Taipei` 這種 ZoneId 字串時 JSON 反序列化會失敗，回傳 400。
- **夏令時間**：選地區時區時，當地執行時刻固定，實際時間點隨夏令時間改變。例如 `AMERICA_NEW_YORK` 每天 09:30，冬令是台灣 22:30，夏令是台灣 21:30。切換當天不存在的時間（例如春天的 02:30）會順延一小時，隔天恢復原本的時刻；重複的時間取較早的那一次。
- **`startTime`**：是任務時區的當地時間（牆上時間），不帶 offset，例如 `2026-12-02T03:00:00`。
- **`nextRunTime`、預覽時間**：是 UTC 時間點，帶 `Z`，例如 `2026-12-01T19:00:00Z`。前端用系統時區顯示；要顯示任務的當地時間時，可以用預覽回應的 `timeZone` 換算。預覽回應的 `timeZone` 是實際使用的 ZoneId，`GMT_P00` 會顯示為 `GMT`，`AMERICA_NEW_YORK` 會顯示為 `America/New_York`。
- **修改時區**：`startTime` 保留同樣的當地時間，只是改用新的時區解讀，所以實際執行的時間點會改變。例如 `18:30` 從 `GMT_P08` 改為 `GMT_P00`，會從台灣 18:30 變成台灣隔天 02:30。
- **執行紀錄時間**：`lastRunTime`、執行紀錄的 `startTime`/`endTime`、`createdTime`/`updatedTime` 一律是 UTC 時間點，帶 `Z`，與任務的 `timeZone` 無關。

## LocalScheduledTaskTO

| 欄位 | 說明 |
| --- | --- |
| `taskId` | 新增時留空。 |
| `taskType` | `DISK_REFRESH` 或 `SQLITE_BACKUP`。 |
| `targetId` | 任務目標，依類型而定。 |
| `scheduleType`、`intervalValue`、`intervalUnit`、`startTime` | 見「排程方式」。`startTime` 是 `timeZone` 的當地時間。 |
| `forceRunOnStartup` | 啟動時強制執行，留空視為 false。 |
| `timeZone` | `Global.Timezones` 的名稱，例如 `GMT_P08`。留空時使用系統時區（`setting.system_time_zone`）。見「時區」。 |
| `params` | 任務參數物件，依類型而定。 |
| `enabled` | 是否啟用，留空視為啟用。停用後會取消排程，但保留設定。 |
| `description` | 備註。 |
| `nextRunTime` | 唯讀，下次排程執行時間（UTC 時間點）。NONE 或停用時為 null。ONCE 已過期時，代表將在下次啟動時補跑。 |
| `lastRunTime`、`lastStatus`、`lastMessage` | 唯讀，儲存時會忽略前端傳入的值。 |

狀態值：`RUNNING`、`SUCCESS`、`FAILED`、`SKIPPED`。觸發方式：`SCHEDULE`、`STARTUP`、`MANUAL`。

## 排程預覽

`POST /api/local-scheduled-task/schedule/preview`

```json
{
  "scheduleType": "INTERVAL",
  "intervalValue": 1,
  "intervalUnit": "MONTH",
  "startTime": "2026-01-31T18:30:00",
  "forceRunOnStartup": false,
  "timeZone": "GMT_P08",
  "count": 4
}
```

回應：

```json
{
  "description": "每 1 個月執行一次，從 2026-01-31 18:30:00 開始",
  "timeZone": "GMT+08:00",
  "nextRunTimes": ["2026-12-31T10:30:00Z", "2027-01-31T10:30:00Z", "2027-02-28T10:30:00Z", "2027-03-31T10:30:00Z"]
}
```

- `count` 預設 5，上限 20。
- ONCE 固定回傳 1 筆（現在 + 延遲）。NONE 回傳空陣列。
- 設定不合法時回傳 400，回應內容為錯誤原因，可以直接顯示在表單上。

## 任務類型

### DISK_REFRESH

呼叫與 `GET /api/disk/refresh` 相同的邏輯，不需要 `targetId` 和 `params`。

### SQLITE_BACKUP

使用 SQLite `VACUUM INTO` 產生一致的線上備份。資料庫使用中也能安全備份，不需要停機。

備份目標由 `params` 決定，不使用 `targetId`：

| 參數 | 必填 | 說明 |
| --- | --- | --- |
| `configId` | 是 | 備份目標。`isFixed = true` 時為固定值 `LOCAL` 或 `CURRENT`，否則為 `database_config.config_id`。 |
| `isFixed` | 否 | `configId` 是否為固定值，預設 `false`。 |

| isFixed | configId | 備份對象 | 檔名前綴 |
| --- | --- | --- | --- |
| `true` | `LOCAL` | local DB（`%APPDATA%\listProjectData\local.sqlite`） | `local_` |
| `true` | `CURRENT` | 執行當下 `setting.current_dynamic_database` 指向的 dynamic DB。不是 SQLite 時，該次執行記為 `SKIPPED` | `dynamic_<config_name>_` |
| `true` | 其他值 | 儲存時回傳 400 | — |
| `false` | `database_config.config_id` | 該資料庫，必須是 SQLite，否則儲存時回傳 400 | `dynamic_<config_name>_` |

備份位置與份數固定：

- 備份目錄：`%APPDATA%\listProjectData\backup`，不存在時會自動建立。
- 同一來源保留最新 5 份。

備份檔名格式為 `<前綴>_yyyyMMdd_HHmmss_SSS.sqlite`，時間是系統時區（`setting.system_time_zone`）的當地時間。每次備份後，會刪除同一前綴中超過 5 份的最舊檔案。目錄中的其他檔案不受影響。

PostgreSQL 不支援備份。

範例：每天 03:00 備份 local DB，並在啟動時也備份一次。

```json
{
  "taskType": "SQLITE_BACKUP",
  "scheduleType": "INTERVAL",
  "intervalValue": 1,
  "intervalUnit": "DAY",
  "startTime": "2026-12-02T03:00:00",
  "forceRunOnStartup": true,
  "timeZone": "GMT_P08",
  "params": { "configId": "LOCAL", "isFixed": true },
  "enabled": true
}
```

## 執行行為

- 排程只在 `app.local-schedule.enabled = true` 的程序執行。正式區與測試區在同一台電腦共用 local DB，所以預設為 `false`（`application.yml`），只有 `application-prod.yml` 開啟。關閉時：
  - 啟動時不載入任務、不執行 `forceRunOnStartup`、不把 `RUNNING` 改為 `FAILED`（避免誤標另一個程序正在執行的紀錄）。
  - 儲存任務照常寫入 DB，但不會註冊排程。正式區要重新啟動才會套用從測試區修改的設定。
  - 仍可手動執行。
- 應用程式啟動完成（`ApplicationReadyEvent`）後，載入所有啟用中的任務。
- 上次因重啟而中斷、狀態仍是 `RUNNING` 的任務與紀錄，在啟動時會改為 `FAILED`。
- INTERVAL 在停機期間錯過的執行不補跑；需要的話請開啟 `forceRunOnStartup`。ONCE 一律補跑。
- 同一任務上一次尚未結束時，新的觸發會記為 `SKIPPED`。此時手動執行會回傳 409。
- 執行失敗不會影響其他任務。失敗原因寫入 `lastMessage` 和執行紀錄。
- 每個任務只保留最新 100 筆執行紀錄。
- 排程使用獨立的執行緒池（2 條執行緒，名稱前綴 `local-sched-`）。這個執行緒池不註冊為 Spring bean，以免取代 Spring Boot 預設的 `applicationTaskExecutor`。

## 資料表

定義在 `src/main/resources/local.sql`：

- `local_scheduled_task`：任務設定與上次執行狀態。
- `local_scheduled_task_log`：執行紀錄。

表名加上 `local_` 前綴，以便和之後 dynamic DB 的排程表區隔。
