# 分頁爬蟲

執行入口為 `SpiderService.executePagination(spiderPaginationId, force)`。

```http
POST /api/spider/execute-pagination?spiderPaginationId=anime&force=false
```

API 送出背景任務後立即回傳 `SpiderJobTO`，任務結束時 `message` 為本次成功寫入的筆數（跳過更新的資料不計入），資料請另以 `/api/spider-pagination-data` 查詢。
同一個 `spiderPaginationId` 已有進行中的任務時（不論 groupId）回傳 409。詳見 [爬蟲背景任務](spider-job.md)。

抓取期間不寫入資料庫，所有參數組執行完後才一次批次儲存。
中途失敗時，會先儲存已抓到的資料再拋出錯誤；失敗那一組已抓到的部分不會寫入 `lastSuccessTime`，下次執行會重抓，該組的舊資料也不會被刪除。

### 刷新單一群組

```http
POST /api/spider/execute-pagination?spiderPaginationId=anime&groupId=anime-2026&force=true
```

- `groupId` 省略或空白時執行全部參數組；指定時只執行 `groupIdTemplate` 產生該 groupId 的參數組，只讀取、清理該組的既有資料。
- `force` 照傳入值套用更新控制。
- 資料表不保存參數值，groupId 只能由目前的參數組合反推；參數設定變更後已產生不出該 groupId 時回傳 400，不發出任何請求。
- 多個參數組產生同一個 groupId 時全部執行，與全量執行相同。

## 資料與翻頁

- `paramSettings` 依 `seq` 排序，展開為參數的所有組合。沒有參數時執行一次。
- `groupIdTemplate`、`startUrl` 使用 `{{$.year}}` 等 JSONPath 範本注入目前參數。
- 每頁獨立擷取一份物件，再由 `itemRuleKey`、`itemIdPath` 拆成多筆項目，一個項目存一筆；主鍵為 `(spiderPaginationId, groupId, dataId)`。

### 參數組合預覽

```http
POST /api/spider-pagination/preview-params
```

Body 為 `SpiderPaginationTO`（尚未儲存的設定也可以），使用 `paramSettings`、`groupIdTemplate`、`startUrl`、`updateControl`；
並以 `spiderPaginationId` 一次讀取既有資料，計算每組的更新控制結果。

```json
[
  {
    "params": { "year": "2026", "page": "001" },
    "groupId": "2026",
    "startUrl": "https://example.com/2026?page=001",
    "lastSuccessTime": "2026-12-01T10:00:00",
    "willUpdate": false,
    "nextUpdateTime": "2026-12-02T10:00:00"
  }
]
```

- 回傳全部組合，順序與實際執行相同。
- `lastSuccessTime`、`willUpdate` 與實際執行（`force=false`）使用相同規則，見[更新控制](#更新控制)；`force=true` 時所有組都會執行。
- `nextUpdateTime`：下次可以更新的時間，即 `lastSuccessTime + 更新間隔`；已到期時為過去的時間。
  新群組、上次失敗、沒有設定更新間隔（每次都會更新），或已過截止時間、間隔到期時已超過截止時間（不會再更新）時為 null，請搭配 `willUpdate` 判斷。
- `spiderPaginationId` 空白或沒有既有資料時，全部視為新群組（`lastSuccessTime = null`、`willUpdate = true`）。
- 時間參數以伺服器當下時間計算終止時間（`CURRENT_DATE`、`RELATIVE_OFFSET` 等）。
- 參數或更新控制設定不完整或不合法（缺少 type、步長非正數、paramKey 重複、FIXED 缺少 lastUpdateDate、USE_PARAM 缺少 lastUpdateTemplate／lastUpdateFormat、範本引用不存在的參數、格式缺少年份或無法解析、有偏移量但缺少單位等）時回傳 400 與錯誤訊息。

### 項目設定

```json
{ "itemRuleKey": "items", "itemIdPath": "id" }
```

- `itemRuleKey`：`extractionRuleList` 中任一規則的 key（必填，且須存在），不限產生方式（`EXTRACT_OBJECTS`、JSON_PATH 陣列等皆可）。
  輸出為陣列時逐項處理；非陣列的單一值或物件視為一筆；null 或缺少時該頁沒有資料，仍繼續翻頁。
- `itemIdPath`：相對於單一項目的 key 或 JSONPath（如 `id`、`$.meta.id`），取得的值即為 `dataId`。
  空白時以項目本身作為 `dataId`（適用字串陣列）。取不到值、或取到物件／陣列時回報錯誤。
- `data`：物件項目整個存入；單一值項目存為 `{ "<itemRuleKey>": 值 }`。頁面層級欄位（如下一頁網址）不會存入。
- 同一組內重複的 `dataId` 保留第一筆（翻頁期間列表變動時可能發生）。
- ID 需要轉換（例如從網址取出數字）時，在產生陣列的規則 pipeline 中處理。

範例：HTML 以 `EXTRACT_OBJECTS` 產生 `items = [{ "id": "17754", "name": "...", "url": "https://anidb.net/anime/17754" }]`，
設定 `itemRuleKey = items`、`itemIdPath = id`，即存成 `dataId = 17754`，dataset 可用 `urlKey = url` 接續抓詳細頁。

### 翻頁
- `nextPageUrlKey` 為下一頁 URL 的 key 或 JSONPath；空白設定、缺少欄位、null、空字串或空列表皆終止翻頁。
- 下一頁可用相對 URL；同一組參數重複 URL 時會停止並回報錯誤。
- `nextPageUrlKey` 可讀取單一值或單元素列表；多元素列表會回報錯誤。
- Headers、Cookies 使用 `SPIDER_PAGINATION` 類型與 `spiderPaginationId` 關聯。
- `requestIntervalMs` 在後續請求前等待，跨參數組也計入；不控制不同執行任務間的流量。

## 更新控制

更新控制以群組（一組參數產生的 groupId）為單位，決定該組本次是否執行。
群組的上次成功時間取該組所有資料中**最晚**的 `lastSuccessTime`（整組成功時抓到的每一筆都寫入同一個完成時間；
保留歷史時已下架的舊資料留著較早的時間，不影響群組時間）。
以下情況一律執行：新群組、從未成功過、上次成功之後又失敗過。
「上次成功之後又失敗過」以 `lastSuccessTime` 為 null 的資料判斷：其 `updatedTime` 不早於上次成功時間才算；
較早的 null 資料是之後已成功、但沒再抓到的舊資料，忽略。
其餘群組依以下規則決定：

- `lastUpdateMode = FIXED`：超過 `lastUpdateDate` 後停止更新。
- `lastUpdateMode = USE_PARAM`：由參數組出截止時間，不會改變參數本身（`lastUpdateTemplate`、`lastUpdateFormat` 必填）：
  1. `lastUpdateTemplate` 以 `{{$.key}}` 注入目前參數組成字串，與 `startUrl` 寫法相同，可引用任何參數或組合多個參數。
  2. 以 `lastUpdateFormat` 解析該字串；格式沒有的欄位，月／日補 1、時間補 0；日超過該月天數時調整為月底（如 `2025-02-31` → 2/28）。
  3. 加上 `lastUpdateOffset` / `lastUpdateOffsetUnit`（可為負數；有數量時單位必填；月底自動調整，如 12-31 加 2 個月為 2-28）。

  ```json
  { "lastUpdateMode": "USE_PARAM",
    "lastUpdateTemplate": "{{$.year}}-12-31 23:59:59.999", "lastUpdateFormat": "yyyy-MM-dd HH:mm:ss.SSS",
    "lastUpdateOffset": 2, "lastUpdateOffsetUnit": "MONTH" }
  ```
  參數 `year = 2025` 時，2026-02-28 23:59:59.999 之後停止更新。年份請用 `yyyy`；`YYYY` 是週基年，年底跨週時會得到下一年。
  舊設定的 `lastUpdateParamKey` 已移除（讀取時忽略），請改為 `lastUpdateTemplate = {{$.<paramKey>}}`、`lastUpdateFormat` = 該參數的 `timeFormat`。
- `updateIntervalMode = FIXED`：到達 `lastSuccessTime + updateInterval/updateIntervalUnit` 才更新。
- `updateIntervalMode = USE_PARAM`：使用指定 TIME_RANGE 參數的 `timeInterval/timeIntervalUnit` 作為重抓間隔。
- `NONE` 不設該項限制；`force=true` 略過期限與間隔。

判定不執行的群組直接跳過，不發出任何請求，既有資料保持不變。
時間參數的 `startTime`、`endTime`、`lastUpdateDate` 與 `USE_PARAM` 解析出的截止時間，都是系統時區（`setting.system_time_zone`）的當地時間；`CURRENT_DATE` 等「現在」也以系統時區計算。`lastSuccessTime` 存的是 UTC 時間點，判斷更新時會先轉成系統時區的當地時間再比較。見 [時間與時區約定](time-zone.md)。日期範圍含起點與終點，數字與時間步長需為正數。

## 既有資料庫

建表 SQL 只適用新表；既有表需遷移主鍵，不能只增加 `group_id` 欄位。
請先備份並替既有紀錄決定正確的 groupId，舊資料無法一律從 dataId 反推分組。

PostgreSQL：加入並填妥 `group_id`，設為 NOT NULL，再將原主鍵改為
`PRIMARY KEY (spider_pagination_id, group_id, data_id)`。

SQLite：建立具有新三欄主鍵的表，將舊資料連同指定的 groupId 複製過去，確認後切換表名。
舊設定 JSON 中的 `dataIdTemplate` 需改為 `groupIdTemplate`；`dataIdKey` 已移除，改設定 `itemRuleKey`、`itemIdPath`。
以 `dataIdKey` 產生的舊資料為一頁一筆，與現行一項目一筆不相容，請刪除後重新執行。

單筆查詢、刪除及存在檢查 API 現在都需要 `spiderPaginationId`、`groupId`、`dataId` 三個參數。
