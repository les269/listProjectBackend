# 網頁主控台（Console Log）

前端可即時顯示後端主控台的內容。後端把所有經過 logback 的輸出保存在記憶體，提供補抓用的 API，並透過主控台專用的 SSE 推送新增的行。
內容只存在記憶體中：最多保留最近 2000 行，重啟即清空，不寫入資料庫。

## 收集範圍

- 與後端終端機看到的相同：Spring、Tomcat、Hibernate SQL（`org.hibernate.SQL`，DEBUG）與本專案的所有 log，從程序啟動的第一行開始。
- 等級跟主控台一致，後端不另外過濾。
- 不包含 Spring Boot 啟動 banner，也不包含第三方套件直接寫入 `System.out` 的內容。

## API

### 補抓：`GET /api/console-log/recent`

| 參數 | 說明 |
| --- | --- |
| `afterSeq`（選填，`Long`） | 只回傳 `seq` 大於此值的行；未帶時回傳記憶體中的全部內容（最多 2000 行） |

回傳 `ConsoleLogTO[]`，依 `seq` 由小到大排序；沒有新內容時回傳空陣列。

### 即時：`GET /api/console-log/stream`（SSE，事件名稱 `console-log`）

- 主控台專用的連線，與通知用的 `/api/notification/stream` 分開，量大的 log 不會推給沒在看主控台的頁面。只在主控台頁開啟時連線，離開頁面（`ngOnDestroy`）時呼叫 `close()`。
- 沒有任何連線時，後端不推送也不保留待推內容，連上後一律先用 `recent` 補抓。
- 新增的行約每 500ms 批次送出一次，`data` 為 `ConsoleLogTO[]`，依 `seq` 由小到大排序；沒有新內容時不送。
- 只推送該次之後新增的行，不包含連線前的歷史內容，因此需要搭配 `recent` 使用。
- 這條連線只會送出 `console-log` 事件，另外每 25 秒送一次心跳註解行，維持連線不被中斷。
- 瀏覽器對同一個後端最多同時開 6 條 HTTP/1.1 連線（所有分頁共用），主控台頁會同時使用通知與主控台兩條 SSE，因此不要同時開太多個主控台分頁。

## `ConsoleLogTO`

| 欄位 | 型別 | 說明 |
| --- | --- | --- |
| `seq` | `number` | 由 1 起遞增的序號，後端重啟後從 1 重新開始 |
| `time` | `string` | UTC 時間點，ISO 格式帶 `Z`，例如 `2026-12-09T01:42:43.515703700Z` |
| `level` | `string` | `TRACE` / `DEBUG` / `INFO` / `WARN` / `ERROR` |
| `logger` | `string` | logger 全名，例如 `org.hibernate.SQL`、`com.lsb.listProjectBackend.service.spider.SpiderExecutionService` |
| `thread` | `string` | 執行緒名稱，例如 `main`、`tomcat-handler-9`、`spider-job-1` |
| `message` | `string` | 已代入參數的訊息，可能包含換行 |
| `stackTrace` | `string \| null` | 有例外時為完整的 stack trace（多行），沒有則為 `null` |

範例：

```json
[
  {
    "seq": 48,
    "time": "2026-12-09T01:42:43.515703700Z",
    "level": "DEBUG",
    "logger": "org.hibernate.SQL",
    "thread": "tomcat-handler-9",
    "message": "SELECT COUNT(*) FROM notification WHERE read_time IS NULL",
    "stackTrace": null
  }
]
```

```ts
export interface ConsoleLogTO {
  seq: number;
  time: string;
  level: 'TRACE' | 'DEBUG' | 'INFO' | 'WARN' | 'ERROR';
  logger: string;
  thread: string;
  message: string;
  stackTrace: string | null;
}
```

## 前端同步流程

1. 先監聽 SSE 的 `console-log` 事件。在 `recent` 回應之前收到的資料先暫存，不要直接丟掉。
2. 呼叫 `recent` 取得歷史內容，再把暫存的事件合併進去。
3. 以 `seq` 去除重複：只附加 `seq` 大於目前最後一筆 `seq` 的資料。SSE 與 `recent` 可能有重疊，這是正常的。
4. EventSource 每次連上時（`open` 事件，包括第一次連線和斷線重連），都呼叫 `recent`（不帶參數），比對結果：
   - 回傳為空陣列，或最後一筆的 `seq` 小於目前的 `lastSeq`：代表後端已經重啟，序號從 1 重新開始。這時清空畫面，用這次的結果整份取代。
   - 其他情況：只附加 `seq` 大於 `lastSeq` 的行。
   後端重啟一定會讓 SSE 斷線，所以只要在 `open` 時判斷就夠了。SSE 連線大約每 30 分鐘逾時重連一次，每次重連最多取回 2000 行，負擔可以接受。
5. 可能有缺漏：斷線太久，或後端在短時間內輸出超過 2000 行時，最舊的行已經被丟掉了。如果補抓到的第一筆 `seq` 大於 `lastSeq + 1`，可以在畫面上插入一行「中間有 N 行已不在緩衝中」。

```ts
const source = new EventSource(`${baseUrl}/api/console-log/stream`); // ngOnDestroy 時 source.close()
let lastSeq = 0;
let synced = false;
let pending: ConsoleLogTO[] = [];

function append(logs: ConsoleLogTO[]) {
  const fresh = logs.filter(log => log.seq > lastSeq);
  if (!fresh.length) return;
  lastSeq = fresh[fresh.length - 1].seq;
  lines.push(...fresh);
  trimToLimit();
}

source.addEventListener('console-log', event => {
  const logs: ConsoleLogTO[] = JSON.parse((event as MessageEvent).data);
  if (synced) {
    append(logs);
  } else {
    pending.push(...logs);
  }
});

source.addEventListener('open', async () => {
  synced = false;
  const recent = await fetchRecent(); // GET /api/console-log/recent
  const restarted = recent.length === 0 || recent[recent.length - 1].seq < lastSeq;
  if (restarted) {
    lines = [];
    lastSeq = 0;
  }
  append(recent);
  append(pending);
  pending = [];
  synced = true;
});
```

## 畫面建議

- 依 `level` 上色，`ERROR` 和 `WARN` 要明顯。`stackTrace` 預設收合，點開才顯示。
- 前端保留的行數要有上限（例如 5000 行），超過就移除最舊的行。爬蟲執行時加上 SQL 輸出，每秒可能有數十行。行數多時用虛擬捲動（例如 CDK `cdk-virtual-scroll-viewport`）。
- 自動捲到底：使用者往上捲時暫停，捲回底部後恢復，另外提供「暫停／繼續」按鈕。
- 篩選（都只在前端做）：
  - 等級：預設可以隱藏 `DEBUG`，因為 Hibernate SQL 都是 `DEBUG`。
  - 關鍵字：搜尋 `message` 與 `logger`。
  - logger：例如只看 `com.lsb.` 開頭的 log。
- 「清空」只清前端畫面。清空後保留 `lastSeq`，避免重連補抓時又把舊內容載回來。
- `logger` 名稱很長，可以縮寫顯示，例如 `c.l.l.s.s.SpiderExecutionService`，滑鼠移上去時顯示全名。
- 這個頁面也會在平板和手機上使用：窄螢幕時隱藏 `thread` 和 `logger` 欄，訊息要能自動換行。

## 注意

- log 原封不動顯示，其中可能包含爬蟲的請求網址，網址參數裡可能有 token。目前 log 不會輸出 cookie、header 或帳密。
- API 沿用 `config/WebConfiguration` 的全域 CORS 設定（允許所有來源），沒有驗證機制。只要能連到後端的裝置都能讀取，包括同一個網段的平板和手機。
