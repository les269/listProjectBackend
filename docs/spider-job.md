# 爬蟲背景任務

耗時的爬蟲與刷新動作改為背景執行：API 送出後立即回傳任務（`SpiderJobTO`），完成或失敗時透過 SSE 與通知告知前端。
同一份資料不可同時執行兩個任務，衝突時回傳 HTTP 409。

## 會建立任務的 API

| API | 任務類型 `jobType` | 佔用的鎖 `lockKeys` | 回傳 |
| --- | --- | --- | --- |
| `POST /api/spider/execute-pagination` | `PAGINATION` | `PAGINATION:{spiderPaginationId}` | `SpiderJobTO` |
| `GET /api/dataset/refresh` | `DATASET` | `DATASET:{name}`；pagination 類型再加 `PAGINATION:{spiderPaginationId}` | `SpiderJobTO` |
| `POST /api/dataset/name-list/refresh` | 每個 dataset 一個 `DATASET` 任務 | 各自的鎖，同上 | `List<SpiderJobTO>` |
| `GET /api/dataset/group/refresh` | `DATASET_GROUP` | `GROUP:{groupName}` 與所有綁定此群組的 `DATASET:{name}` | `SpiderJobTO` |
| `GET /api/group-dataset/refresh` | `GROUP_DATASET` | 同上 | `SpiderJobTO` |

- 三種 Dataset／群組刷新都可帶 `force`（預設 `false`），鎖與一般刷新相同，`params` 會包含 `force`；行為見 [強制刷新與失敗處理](group-dataset-spider.md#強制刷新與失敗處理)。
- 分頁爬蟲的鎖不含 groupId：執行全部與刷新單一群組互斥，不同 groupId 之間也互斥。
- 群組刷新鎖住群組底下所有 dataset：dataset 刷新中時群組不可刷新，群組刷新中時其下的 dataset 也不可刷新。
- pagination 類型的 dataset 刷新會先執行分頁爬蟲，所以也佔用分頁爬蟲的鎖：分頁爬蟲進行中時不可刷新使用它的 dataset，反之亦然。
- `name-list/refresh` 整批送出，任何一個 dataset 被鎖住時全部不送出。
- 同一批送出的任務之間鎖重複時（例如兩個 dataset 共用同一個 `spiderPaginationId`），回傳 409 `SPIDER_JOB_BATCH_CONFLICT`，全部不送出；需分開刷新。
- 分頁爬蟲、dataset、群組不存在時回傳 404，不建立任務。
- `/api/spider/use-url`、`/api/spider/use-prime-key` 維持同步執行，不建立任務。

## 只檢查、不佔鎖的動作

| 動作 | 擋下條件 |
| --- | --- |
| `POST /api/dataset/quick-refresh` | `DATASET:{name}` 或 `GROUP:{groupName}` 被佔用 |
| `POST /api/setting/changeDatabase` | 有任何進行中的任務 |
| `POST /api/setting/update`、`/api/setting/update/all` 改變 `current_dynamic_database` 的值 | 有任何進行中的任務 |
| `POST /api/sys/refresh-dynamic-datasource` | 有任何進行中的任務 |

任務進行中禁止切換資料庫與重建連線，因此任務從送出到結束都使用同一個 dynamic DB。

## 任務狀態

`QUEUED` → `RUNNING` → `SUCCESS` / `FAILED`

- 背景固定 2 條執行緒（`Global.SPIDER_JOB_POOL_SIZE`），超過的任務以 `QUEUED` 排隊。
- 進行中指 `QUEUED` 或 `RUNNING`，兩者都佔鎖。
- `message`：成功時為結果摘要（例如「共 12 筆資料」），失敗時為錯誤訊息。遇到驗證頁時同樣為 `FAILED`，並另外寫入 `CHALLENGE_REQUIRED` 通知（見 [Host 憑證與驗證通知](host-credential.md)）。Dataset 刷新中途停止時，已完成的資料已儲存，訊息列出成功、查無資料、失敗、未執行的筆數。
- 結束時寫入一則 `SPIDER_JOB_FINISHED` 通知：成功為 `INFO`，失敗為 `ERROR`；`params` 含 `jobId`、`jobType`、`status` 與任務參數。
- 已結束的任務保留 7 天（`Global.SPIDER_JOB_KEEP_DAYS`），在啟動與每次送出任務時清理。
- 目前不支援取消任務。

## 前端同步

- `GET /api/notification/stream` 的 `spider-job` 事件：任務送出、開始、結束時推送**目前所有進行中任務的完整清單**（可能為空陣列），前端直接整份取代。
- `GET /api/spider-job/active`：進行中的任務，供初次載入或 SSE 重連後同步。
- `GET /api/spider-job/latest?limit=`：最近的任務（含已結束），預設 50 筆、最多 200 筆。
- `POST /api/spider-job/fail?jobId=`：手動把卡住的任務標為 `FAILED`（訊息「手動標記為失敗」）並釋放鎖，回傳更新後的任務；不存在回傳 404，已結束回傳 400。
  只改狀態，不會停止仍在執行的程式：排隊中的不再執行；執行中的跑完後結果不覆蓋 `FAILED`，也不發結束通知，但執行期間寫入的資料仍會保留。
- 按鈕是否可執行：該按鈕會用到的鎖（見上表）出現在任何進行中任務的 `lockKeys` 時不可執行。

`SpiderJobTO` 欄位：`jobId`、`jobType`、`description`、`lockKeys`、`databaseKey`、`params`、`status`、`message`、`createTime`、`startTime`、`endTime`。

## 儲存、心跳與重啟

- 存於 local DB 的 `spider_job`（見 `local.sql`），`lock_keys`、`params` 為 JSON 字串。
- `instance_key` 為執行任務的程序（`server.port`）。正式區與測試區共用 local DB，衝突檢查會看到另一個程序的任務；重啟時只把自己殘留的 `QUEUED` / `RUNNING` 標為 `FAILED`（訊息「應用程式重啟，任務中斷」）。
- 程序被直接終止（`gradlew deploy` 的 `schtasks /end`、當機）時任務會停在進行中。執行中的程序每 30 秒（`Global.SPIDER_JOB_HEARTBEAT_SECONDS`）更新自己所有進行中任務的 `heartbeat_time`；任何程序讀取進行中任務時，超過 120 秒（`Global.SPIDER_JOB_STALE_SECONDS`）沒有心跳的任務標為 `FAILED`（訊息「執行任務的程序已停止回應，任務中斷」）並釋放鎖。`heartbeat_time` 為空時以 `create_time` 判斷。
- 心跳只供後端判斷，不回傳前端；前端只會看到該任務從進行中清單消失。
- 送出與切換資料庫的檢查以 `synchronized` 保護，只在單一程序內有效；兩個程序幾乎同時送出相同任務時仍可能都成功。
