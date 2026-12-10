# TIME_FORMAT 來源時區規格

## 背景

爬蟲的 `TIME_FORMAT` pipeline 只能設定**輸出時區**，無法指定來源字串屬於哪個時區。目前 `DateUtils.parseDateTime` 處理沒有 offset 的字串時，一律當成 UTC：

| 來源字串 | 目前的解讀 |
| --- | --- |
| `2026-12-09T14:30:00Z`、`2026-12-09T14:30:00+08:00` | 依字串上的 offset，正確 |
| `2026-12-09 14:30`（沒有 offset） | 當成 UTC 的 14:30 |
| `2026-12-09`（只有日期） | 當成 UTC 的 00:00 |

這會造成以下問題：

1. **台灣網站的時間多出 8 小時**：來源 `14:30`、輸出 `GMT_P08`，結果是 `22:30`。目前只能用 `skipTimezoneConversion` 繞過。
2. **日期在負時區會變成前一天**：`2026-12-09` 被當成 UTC 午夜，輸出成 `GMT_M05` 會變成 `2026-12-08 19:00`，格式化成 `yyyy-MM-dd` 就是 `2026-12-08`。美股的交易日會因此錯一天。
3. **不支援夏令時間**：`Global.Timezones` 只有固定偏移。美東在夏令時間是 -4，其餘期間是 -5，沒有任何一個選項全年都正確。

## 目標

- 可以指定來源時區，沒有 offset 的字串依來源時區解讀。
- 只有日期的值不做時區換算。
- 支援有夏令時間的地區時區。
- 既有的爬蟲設定行為完全不變。

## 調整內容

### 1. `TimeFormatOption` 新增 `sourceTimezones`

```java
@Data
public class TimeFormatOption {
    private String format;                  // 輸出格式
    private String formatParsed;            // 輸入格式，可空
    @Enumerated(EnumType.STRING)
    private Global.Timezones timezones;     // 輸出時區
    @Enumerated(EnumType.STRING)
    private Global.Timezones sourceTimezones; // 新增：來源時區，可空
    private boolean skipTimezoneConversion;
}
```

`TimeFormatOption` 是 `ValuePipeline` 的一部分，以 JSON 存在爬蟲設定裡，**不需要改動 DB schema**。舊資料沒有這個欄位，反序列化後就是 `null`。

`CURRENT_TIME` 使用的 `currentTimeFormatOption` 也是 `TimeFormatOption`，但它沒有來源字串，所以不使用 `sourceTimezones`。

### 2. 解析規則

依序判斷來源字串：

| 來源字串 | `sourceTimezones` 有值 | `sourceTimezones` 為空 |
| --- | --- | --- |
| 有 offset（`Z`、`+08:00`） | 以字串上的 offset 為準，忽略 `sourceTimezones` | 以字串上的 offset 為準 |
| 有時間、沒有 offset | 依 `sourceTimezones` 解讀 | 當成 UTC（維持現狀） |
| 只有日期 | 不換算時區，見第 3 點 | 不換算時區，見第 3 點 |

解讀出時刻之後，再依現有規則輸出：

- `skipTimezoneConversion = false`：換算成 `timezones` 的時間後再格式化。
- `skipTimezoneConversion = true`：不換算，直接用解讀出的時間格式化。字串有 offset 就用字串的 offset，沒有的話就照原本的牆上時間輸出。

`timezones`（輸出時區）維持必填。為空時整個 pipeline 不處理、原值回傳，與現狀相同。

### 3. 只有日期的值不換算時區

日期代表「某一天」，不是某個時刻，換算時區只會讓它跑到前一天或後一天。

- 來源只有日期時，**一律不做時區換算**，不管 `skipTimezoneConversion`、`sourceTimezones`、`timezones` 怎麼設定。
- 輸出格式如果包含時間欄位（例如 `HH:mm`），時間部分輸出 `00:00`。
- 輸出格式如果包含 offset（例如 `XXX`），就用 `sourceTimezones`，沒有的話用 `timezones`，作為該日午夜的 offset。`skipTimezoneConversion = true` 時則用 `sourceTimezones`，沒有的話用 UTC，與有時間、沒有 offset 的字串規則一致。

**這是唯一會改變既有行為的地方**。目前在 `GMT_M01` ~ `GMT_M12` 下，只有日期的值會變成前一天，在 `GMT_P01` ~ `GMT_P12` 下則是日期不變、時間變成非 00:00。調整後兩種情況的日期都維持原樣。既有設定如果依賴舊的結果，需要人工確認。

### 4. `Global.Timezones` 新增地區時區

`toZoneId()` 原本就是 `ZoneId.of(value)`，可以直接支援 IANA 時區名稱，夏令時間會自動處理。

建議新增的項目：

| enum | value | 用途 |
| --- | --- | --- |
| `UTC` | `UTC` | 明確表示 UTC，與 `GMT_P00` 等價 |
| `ASIA_TAIPEI` | `Asia/Taipei` | 台灣 |
| `ASIA_TOKYO` | `Asia/Tokyo` | 日本 |
| `ASIA_SHANGHAI` | `Asia/Shanghai` | 中國 |
| `ASIA_HONG_KONG` | `Asia/Hong_Kong` | 香港 |
| `AMERICA_NEW_YORK` | `America/New_York` | 美東、美股（NYSE、NASDAQ） |
| `AMERICA_CHICAGO` | `America/Chicago` | 美中 |
| `AMERICA_LOS_ANGELES` | `America/Los_Angeles` | 美西 |
| `EUROPE_LONDON` | `Europe/London` | 英國 |

既有的 `GMT_*` 項目全部保留，舊資料不受影響。

**夏令時間切換時段的規則**（Java `ZonedDateTime.of` 的預設行為）：

- 時間不存在（春天跳過的那一小時，例如美東 `02:30`）：往後順延一小時。
- 時間重複（秋天重複的那一小時，例如美東 `01:30`）：取較早的那一次（夏令時間）。

### 5. 連帶影響：排程的 `timeZone`

排程 `LocalScheduledTask.timeZone` 也是使用 `Global.Timezones`，新增地區時區後排程會自動支援，選 `AMERICA_NEW_YORK` 就會跟著夏令時間調整。

需要一起更新 `docs/scheduled-task.md` 的「時區」段落：

- 「固定偏移，沒有日光節約時間」改為：`GMT_*` 是固定偏移，地區時區會依夏令時間調整。
- 預覽回應的 `timeZone` 會顯示 ZoneId，例如 `America/New_York`。
- 「不合法的值」的例子（`Asia/Taipei`）要換掉，因為 `ASIA_TAIPEI` 已經合法。正確的寫法是 enum 名稱，`Asia/Taipei` 這種 value 字串仍然不合法。

`LocalScheduleCalculator` 需要確認 INTERVAL 遇到夏令時間切換時的行為，例如每天 02:30 執行，遇到跳過的那天會怎麼處理。這部分要補測試，必要時另外定義規則。

## 使用建議

不屬於程式行為，寫在使用說明裡：

- 輸出格式建議帶 offset，例如 `yyyy-MM-dd'T'HH:mm:ssXXX`。這樣存進 dataset 的字串本身就帶有時區，之後讀取不會有歧義。
- 美股時間用 `AMERICA_NEW_YORK`，不要用 `GMT_M05` 或 `GMT_M04`。
- 交易日、財報日這類只有日期的值，輸出格式只用 `yyyy-MM-dd`。

## 前端影響

前端在 [list-project-angular](https://github.com/les269/list-project-angular) 另一個 repo：

- `TIME_FORMAT` 設定畫面新增「來源時區」下拉選單，允許空值，空值的說明是「沒有 offset 時視為 UTC」。
- 時區下拉選單（`TIME_FORMAT`、`CURRENT_TIME`、排程共用）加入新的地區時區選項。

## 測試案例

`DateUtilsTest` 新增以下案例：

| 來源 | 輸入格式 | 來源時區 | 輸出時區 | 輸出格式 | 預期 |
| --- | --- | --- | --- | --- | --- |
| `2026-12-09 14:30` | `yyyy-MM-dd HH:mm` | `GMT_P08` | `GMT_P08` | `yyyy-MM-dd HH:mm` | `2026-12-09 14:30` |
| `2026-12-09 14:30` | `yyyy-MM-dd HH:mm` | 空 | `GMT_P08` | `yyyy-MM-dd HH:mm` | `2026-12-09 22:30`（維持現狀） |
| `2026-12-09T14:30:00Z` | 空 | `GMT_P08` | `GMT_P08` | `HH:mm` | `22:30`（以字串 offset 為準） |
| `2026-12-09 09:30` | `yyyy-MM-dd HH:mm` | `AMERICA_NEW_YORK` | `ASIA_TAIPEI` | `yyyy-MM-dd HH:mm` | `2026-12-09 22:30`（冬令 -5） |
| `2026-07-09 09:30` | `yyyy-MM-dd HH:mm` | `AMERICA_NEW_YORK` | `ASIA_TAIPEI` | `yyyy-MM-dd HH:mm` | `2026-07-09 21:30`（夏令 -4） |
| `2026-12-09` | 空 | 空 | `GMT_M05` | `yyyy-MM-dd` | `2026-12-09`（原本是 `2026-12-08`） |
| `2026-12-09` | 空 | 空 | `GMT_P08` | `yyyy-MM-dd HH:mm` | `2026-12-09 00:00`（原本是 `08:00`） |
| `2026-03-08 02:30` | `yyyy-MM-dd HH:mm` | `AMERICA_NEW_YORK` | `AMERICA_NEW_YORK` | `HH:mm` | `03:30`（不存在的時間往後順延） |

`skipTimezoneConversion = true` 的既有測試維持通過，另外補一個有設定 `sourceTimezones` 的案例，確認不換算時結果與現狀相同。

`LocalScheduleCalculatorTest` 補充地區時區的案例，包含夏令時間切換日。

## 需要同步更新的文件

- `docs/scheduled-task.md`：見第 5 點。
- `docs/time-format-pipeline.md`：`TIME_FORMAT` 的行為說明，包含解析規則、只有日期的值與使用建議。
