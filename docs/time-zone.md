# 時間與時區約定

前後端共同遵守的時間規則。設計背景見 [spec/system-time-zone.md](../spec/system-time-zone.md)。

## 名詞

| 名詞 | 意義 | 例子 |
| --- | --- | --- |
| 時間點 | 一個確定的瞬間，與時區無關 | `createdTime`、`lastRunTime`、`nextRunTime` |
| 牆上時間 | 使用者設定的「當地幾點」，要搭配時區才有意義 | 排程的 `startTime`、爬蟲分頁參數的 `startTime` |
| 日期 | 某一天，不是某個時刻 | 交易日、`yyyy-MM-dd` 的爬蟲結果 |

## 規則

| 項目 | 時區 | 格式 |
| --- | --- | --- |
| JVM 預設時區 | UTC（`Global.SERVER_TIME_ZONE`，啟動時設定） | — |
| DB 儲存的時間點 | UTC | entity 是 `LocalDateTime`，代表 UTC；SQLite 實際存 epoch 毫秒，PostgreSQL 存不含時區的 `TIMESTAMP` |
| API 回傳與接收的時間點 | UTC | `Instant`，帶 `Z`，例如 `2026-12-12T01:30:00Z` |
| 排程 `startTime` | 任務的 `timeZone`；留空時用 `system_time_zone` | `LocalDateTime`，不帶 offset |
| 爬蟲設定裡的牆上時間 | `system_time_zone` | `LocalDateTime`，不帶 offset |
| 前端顯示時間點 | `system_time_zone` | 由前端換算 |
| 只有日期的值、爬蟲輸出的字串 | 不換算 | 原樣 |

- 送出時間點時必須帶 `Z` 或 offset（例如 `+08:00`），不帶 offset 的字串會回傳 400。
- 後端不依呼叫者的時區換算回傳值，換算一律由前端處理。
- `TIME_FORMAT`、`CURRENT_TIME` pipeline 的時區由 pipeline 自己的設定決定，與這裡的規則無關，見 [TIME_FORMAT pipeline](time-format-pipeline.md)。

## 系統時區：`system_time_zone`

使用者所在的時區，存在 local DB 的 `setting` 表。

- `value` 是 `Global.Timezones` 的名稱，例如 `ASIA_TAIPEI`。`Asia/Taipei` 這種 ZoneId 字串不合法，寫入時回傳 400 `SYSTEM_TIME_ZONE_INVALID`。
- 啟動時如果沒有這筆，會自動寫入 `UTC`。讀到的值不合法時也使用 `UTC`，並記錄 warn log。
- 使用的地方：
  - 排程沒有設定 `timeZone` 時的時區，見 [本機排程任務](scheduled-task.md)。
  - 爬蟲分頁的「現在」（`CURRENT_DATE`、`END_CURRENT_YEAR`、`RELATIVE_OFFSET`）與更新截止時間，見 [分頁爬蟲](spider-pagination.md)。
  - SQLite 備份檔名的時間戳記。
  - 前端顯示時間點。
- 值改變時，後端會發布 `SystemTimeZoneChangedEvent`，排程服務會重新排程所有啟用中、沒有設定 `timeZone` 的任務。

## 前端換算 `Global.Timezones`

`Intl.DateTimeFormat` 的 `timeZone` 不接受 `GMT+08:00`，需要轉換：

| `Global.Timezones` | `Intl` 時區 |
| --- | --- |
| 地區時區，例如 `ASIA_TAIPEI` | IANA 名稱，例如 `Asia/Taipei` |
| `UTC` | `UTC` |
| `GMT_P08` | `Etc/GMT-8` |
| `GMT_M05` | `Etc/GMT+5` |
| `GMT_P00` | `Etc/GMT` |

`Etc/GMT` 的正負號和一般寫法**相反**：`Etc/GMT-8` 代表 UTC+8。
