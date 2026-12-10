# TIME_FORMAT Pipeline

`TIME_FORMAT` 把時間字串轉成指定格式，並可換算時區。設定放在 `ValuePipeline.timeFormat`（`TimeFormatOption`）。值是陣列時，逐一轉換每個元素。

## TimeFormatOption

| 欄位 | 說明 |
| --- | --- |
| `format` | 輸出格式，`DateTimeFormatter` pattern，必填。 |
| `formatParsed` | 輸入格式，可空。空值或不符合時，依序自動嘗試 ISO 的 OffsetDateTime、LocalDateTime、LocalDate。 |
| `timezones` | 輸出時區，`Global.Timezones`，必填。 |
| `sourceTimezones` | 來源時區，`Global.Timezones`，可空。只用於**沒有 offset** 的來源字串，空值時視為 UTC。 |
| `skipTimezoneConversion` | `true` 時不換算時區，只轉換格式。 |

`format` 或 `timezones` 為空時，pipeline 不處理，原值回傳。解析失敗的值也原樣回傳。

`Global.Timezones` 的選項見 [scheduled-task.md](scheduled-task.md#時區)：`GMT_*` 是固定偏移，地區時區（例如 `AMERICA_NEW_YORK`）會依夏令時間調整。

## 解析與換算規則

| 來源字串 | 解讀方式 | `skipTimezoneConversion = false` | `skipTimezoneConversion = true` |
| --- | --- | --- | --- |
| 有 offset，例如 `2026-12-09T14:30:00Z`、`...+08:00` | 以字串的 offset 為準，忽略 `sourceTimezones` | 換算到 `timezones` | 保留字串的 offset |
| 有時間、沒有 offset，例如 `2026-12-09 14:30` | `sourceTimezones` 的當地時間，空值時視為 UTC | 換算到 `timezones` | 不換算，時間照原樣輸出 |
| 只有日期，例如 `2026-12-09` | 該日 00:00，**一律不換算時區** | 日期不變；格式中的 offset 用 `sourceTimezones`，空值時用 `timezones` | 日期不變；格式中的 offset 用 `sourceTimezones`，空值時用 UTC |

只有日期的值代表「某一天」，不是某個時刻，所以不換算，避免在負時區變成前一天。

夏令時間切換時，不存在的時間（例如美東 2026-03-08 02:30）順延一小時，重複的時間取較早的那一次。

## 範例

| 來源 | `formatParsed` | `sourceTimezones` | `timezones` | `format` | 結果 |
| --- | --- | --- | --- | --- | --- |
| `2026-12-09 14:30` | `yyyy-MM-dd HH:mm` | `GMT_P08` | `GMT_P08` | `yyyy-MM-dd HH:mm` | `2026-12-09 14:30` |
| `2026-12-09 14:30` | `yyyy-MM-dd HH:mm` | 空 | `GMT_P08` | `yyyy-MM-dd HH:mm` | `2026-12-09 22:30` |
| `2026-12-09T14:30:00Z` | 空 | `GMT_P08` | `GMT_P08` | `HH:mm` | `22:30` |
| `2026-12-09 09:30` | `yyyy-MM-dd HH:mm` | `AMERICA_NEW_YORK` | `ASIA_TAIPEI` | `yyyy-MM-dd HH:mm` | `2026-12-09 22:30` |
| `2026-07-09 09:30` | `yyyy-MM-dd HH:mm` | `AMERICA_NEW_YORK` | `ASIA_TAIPEI` | `yyyy-MM-dd HH:mm` | `2026-07-09 21:30` |
| `2026-12-09` | 空 | 空 | `GMT_M05` | `yyyy-MM-dd` | `2026-12-09` |

## 使用建議

- 來源網站的時間沒有 offset 時，一定要設定 `sourceTimezones`，不要依賴預設的 UTC。
- 輸出格式建議帶 offset，例如 `yyyy-MM-dd'T'HH:mm:ssXXX`，讓存進 dataset 的字串本身帶有時區。
- 美股時間用 `AMERICA_NEW_YORK`，不要用 `GMT_M05` 或 `GMT_M04`。
- 交易日、財報日這類只有日期的值，輸出格式只用 `yyyy-MM-dd`。

## 行為變更

- 新增 `sourceTimezones`。未設定時，沒有 offset 的字串仍視為 UTC，與舊版相同。
- 只有日期的值不再換算時區。舊版會把它當成 UTC 的 00:00 再換算：負時區會變成前一天，正時區的時間部分會變成 `08:00` 這類值。
