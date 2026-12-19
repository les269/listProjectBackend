# Host 憑證與驗證通知

Host 憑證是使用者為某個 host 手動設定的 headers 與 cookies，該 host 的每個請求都會帶上。爬蟲被網站的驗證頁擋下時，
後端會寫入一筆通知並透過 SSE 推播給前端，提醒使用者更新該 host 的憑證。

## 資料表

兩張表都在 dynamic DB，定義於 `dynamic.sql` 與 `dynamic-postgresql.sql`。

### host_credential

| 欄位 | 說明 |
| --- | --- |
| host | 主鍵，小寫、不含 port，例如 `anidb.net` |
| headers | JSON 陣列，例如 `[{"key":"User-Agent","value":"..."}]` |
| cookies | JSON 陣列，例如 `[{"key":"session","value":"..."}]` |
| updated_time | 更新時間 |

host 必須與請求網址的 host 完全相同，`www.example.com` 與 `example.com` 視為不同。

### notification

| 欄位 | 說明 |
| --- | --- |
| notification_id | 主鍵，UUID |
| type | `Global.NotificationType`，目前只有 `CHALLENGE_REQUIRED` |
| severity | `INFO` / `WARN` / `ERROR` |
| message | 顯示文字，不含次數 |
| params | JSON 物件；驗證通知為 `{"host":"...","url":"..."}`，`url` 為最近一次被擋的網址 |
| dedup_key | 相同 key 合併為一筆；null 表示每次各新增一筆。驗證通知為 `CHALLENGE_REQUIRED:<host>` |
| occurrence_count | 上次已讀後累積的次數 |
| read_time | 已讀時間，null 為未讀 |
| created_time / updated_time | 第一次 / 最近一次發生時間 |

## 通知合併規則

| 事件 | 處理 |
| --- | --- |
| 新的 dedup_key | 新增一筆，次數為 1 |
| 已存在的 dedup_key | 次數加 1、`read_time` 改回 null、以最新的 message 與 params 覆蓋，`updated_time` 更新後排到最前面 |
| 標為已讀 | 設定 `read_time`，次數歸 0 |

## 請求如何套用憑證

1. 每次執行爬蟲開始時，一次讀出全部 `host_credential`。
2. 每個請求先套用爬蟲自己的 headers 與 cookies，再依網址 host 套用憑證，同名的值以憑證為準。
3. 回應狀態為 403、429 或 503，且符合以下任一條件時，視為驗證頁（特徵取自 Cloudflare 的回應格式）：
   - header `cf-mitigated: challenge`
   - `Server` header 含 `cloudflare`，且內容含 `challenge-platform`、`cf-chl` 或 `Just a moment`

## 被擋下時的回應

遇到驗證頁時爬蟲立即停止並寫入通知，後續請求不再送出。

| 執行方式 | 行為 |
| --- | --- |
| 單筆爬蟲（`/api/spider/use-url`、`/api/spider/use-prime-key`、Dataset 快速刷新） | 回傳 HTTP 428 |
| 多筆爬蟲（Dataset 刷新的 `executeBatch`） | `executeBatch` 回傳被擋之前已完成的結果。Dataset 只把這些結果存進 `group_dataset_data`，不重建 `dataset_data`，任務以 `FAILED` 結束；下次一般刷新只爬尚未取得的目標，等全部完成才重建。其他錯誤相同，見 [強制刷新與失敗處理](group-dataset-spider.md#強制刷新與失敗處理) |
| 分頁爬蟲（`execute-pagination`） | 先保存已抓到的資料；在背景執行，任務以 `FAILED` 結束（見 [爬蟲背景任務](spider-job.md)） |

被擋的那一筆（包含多步驟中已完成的前幾步）不保存，下次重新爬。通知寫入失敗只記錄 log，不影響上述流程。

428 的回應內容（`application/problem+json`，格式見 [API 參考](api-reference.md) 的錯誤回應）：

```json
{
  "type": "about:blank",
  "title": "Precondition Required",
  "status": 428,
  "detail": "anidb.net 需要驗證，請更新該 host 的憑證",
  "instance": "/list-project-backend/api/spider/use-url",
  "code": "CHALLENGE_REQUIRED",
  "args": { "host": "anidb.net", "url": "https://anidb.net/anime/1" }
}
```

## 前端流程

1. 開啟頁面時呼叫 `GET /api/notification/unread-count` 與 `GET /api/notification/all`。
   清單依 `updated_time` 由新到舊，最多 200 筆。
2. 以 `EventSource` 連線 `GET /api/notification/stream`，收到 `notification` 事件時，資料是本次新增或更新的通知陣列。
   連線約 30 分鐘逾時，`EventSource` 會自動重連；伺服器每 25 秒送一次心跳註解。
3. 使用者點開 `CHALLENGE_REQUIRED` 通知，從 `params.host` 與 `params.url` 開啟輸入框。
   HttpOnly cookie 無法用 JavaScript 讀取，只能從瀏覽器 DevTools 的 Application → Cookies 複製；
   User-Agent 可在 Console 執行 `navigator.userAgent` 取得。
4. 呼叫 `POST /api/host-credential/test` 試打：

   ```json
   {
     "url": "https://anidb.net/anime/1",
     "headers": [{ "key": "User-Agent", "value": "..." }],
     "cookies": [{ "key": "session", "value": "..." }]
   }
   ```

   `key` 空白的項目會略過；同一個 `key` 出現多次時，以後面的值為準。

   回傳 `{success, challenged, httpStatus, title, message}`。`success` 為 true 才繼續。
5. 呼叫 `POST /api/host-credential/update` 儲存，再以 `POST /api/notification/read` 將該通知標為已讀。
6. 「全部已讀」呼叫 `POST /api/notification/read-all?before=<畫面上最新一筆的 updatedTime>`，
   之後才進來的通知不會被標記。

## 測試

`POST /api/test/notification?host=<host>&url=<url>` 會產生一筆與被擋時相同的 `CHALLENGE_REQUIRED` 通知，並觸發 SSE 推播。

- `host` 預設為 `example.com`；`url` 預設為 `https://<host>/`。
- 同一個 host 重複呼叫會累加次數並改回未讀，可用來測試合併行為。
- 只在非 `prod` profile 提供；正式環境呼叫會回傳 404。
- 另開一個視窗觀察推播：`curl.exe -N http://localhost:8081/list-project-backend/api/notification/stream`

## 限制

- 有些網站的 cookie 會綁定取得時的 User-Agent 與對外 IP。後端與瀏覽器的對外 IP 不同時，憑證可能不會生效。
- 有些網站也會檢查 TLS 指紋。Jsoup 的指紋與瀏覽器不同，部分網站即使憑證正確仍會被擋，所以要先試打。
- 憑證以明文存放在 dynamic DB。
- 通知不會自動清除。
