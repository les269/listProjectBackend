# Pipeline 使用手冊

說明每種 Pipeline 收到不同形狀的資料時，會輸出什麼。範例結果都由實際程式執行得到。

- 想知道某種資料進去會變什麼：看[輸入與輸出總表](#輸入與輸出總表)。
- 想知道某個 Pipeline 怎麼設定：看[轉換型](#轉換型-pipeline)與[來源型](#來源型-pipeline)。
- 想直接抄設定：看[常見組合](#常見組合)。
- 結果跟預期不同：看[容易踩到的地方](#容易踩到的地方)。

## 資料怎麼流動

```text
規則的 selector / jsonPath
   │  取出初始值
   ▼
Pipeline 1 → Pipeline 2 → …   依 seq 由小到大，前一個的輸出是下一個的輸入
   │                          enabled = false 的略過
   ▼
正規化（trim、移除空白、去重）
   │
   ▼
存到結果的 key，後面的規則可以引用
```

規則本身也依 `seq` 執行。所以「目前的值」和「結果資料」是兩件不同的東西：

- **目前的值**：在 Pipeline 之間傳遞的值。
- **結果資料**：前面的規則已經存好的所有 key，用 `price` 或 `$.price` 這樣的路徑讀取。

## 初始值長什麼樣

| 來源 | 有資料 | 沒資料 |
| --- | --- | --- |
| SELECT，有 `selector` | **一定是字串陣列**，只選到一個元素也是 `["文字"]` | `[]` |
| SELECT，`selector` 空白 | — | `null` |
| JSON_PATH | 原本的 JSON 型別：字串、數字、布林、陣列、物件 | `null` |
| JSON_PATH，路徑含 `[*]`、`..` 或過濾條件 | 陣列 | `[]` |
| Header / Cookie | 設定的 `value` 字串 | `null` |

SELECT 最常見的第一步是 `FIRST_VALUE`，把 `["文字"]` 變成 `"文字"`。`EXTRACT_OBJECTS` 子欄位的初始值見 [value-pipeline-input.md](value-pipeline-input.md)。

## 輸入與輸出總表

### 轉換型：處理目前的值

「不變」代表原值直接傳給下一個 Pipeline，不會報錯。

| Pipeline | `null` | 字串 | 數字、布林 | 陣列 | 物件 |
| --- | --- | --- | --- | --- | --- |
| `FIRST_VALUE` | 不變 | 不變 | 不變 | 第一個元素，空陣列變 `""` | 不變 |
| `LAST_VALUE` | 不變 | 不變 | 不變 | 最後一個元素，空陣列變 `""` | 不變 |
| `CONVERT_TO_ARRAY` | `[null]` | `["值"]` | `[12]` | 再包一層 `[[…]]` | `[{…}]` |
| `SPLIT_TEXT` | ⚠ `["null"]` | 字串陣列 | 轉字串再拆，`["12"]` | 每項拆開後攤平成一個陣列 | ⚠ `["{k=v}"]` |
| `JOIN_ARRAY_TO_STRING` | 不變 | 不變 | 不變 | 全是字串才合併；混有其他型別時不變；空陣列變 `""` | 不變 |
| `COMBINE_TO_STRING` | 不變 | 不變 | 不變 | 套用模板後的字串 | 不變 |
| `REPLACE_REGULAR` | 不變 | 取代後的字串 | 不變 | 只處理字串項目 | 不變 |
| `REPLACE_VALUE_MAP` | 不變 | 查到就換成對應值 | 不變 | 逐項查表，含巢狀陣列 | 不變 |
| `CONVERT_TO_CASE` | 不變 | 轉換大小寫 | 不變 | 只處理字串項目 | 不變 |
| `CHINESE_CONVERT` | 不變 | 轉換繁簡 | 不變 | 只處理字串項目 | 不變 |
| `INSERT` | 不變 | 插入文字 | 不變 | 只處理字串項目 | 不變 |
| `DELETE` | 不變 | 刪除字元 | 不變 | 只處理字串項目 | 不變 |
| `MOVE_CHAR` | 不變 | 移動字元 | 不變 | 只處理字串項目 | 不變 |
| `TIME_FORMAT` | ⚠ `"null"` | 轉換後的時間；無法解析時不變 | ⚠ 轉成字串，`"12"` | 每項都處理，非字串項目也轉成字串 | ⚠ `"{k=v}"` |

### 來源型：忽略目前的值，直接產生新值

| Pipeline | 輸出 | 找不到資料時 | 設定空白時 |
| --- | --- | --- | --- |
| `FIXED_VALUE` | 字串 | — | `""` |
| `FIXED_JSON_VALUE` | JSON 解析後的型別 | 解析失敗時輸出原始字串 | 保留目前的值 |
| `CURRENT_DATA_KEY` | 該 key 原本的型別 | `null` | 保留目前的值 |
| `EXTRACT_ATTR` | 字串陣列，已去重 | 沒選到元素時保留目前的值；有元素但沒有該屬性時為 `[]` | 保留目前的值 |
| `EXTRACT_OWN_TEXT` | 字串陣列，已去重 | 沒選到元素時保留目前的值 | — |
| `EXTRACT_OBJECTS` | 物件陣列 | `[]` | 規則執行失敗 |
| `COMBINE_BY_KEY` | 字串 | 佔位符原樣保留 | 保留目前的值 |
| `MERGE_MULTI_OBJ_TO_ARRAY` | 陣列 | 略過該 key，全部找不到時為 `[]` | 保留目前的值 |
| `MERGE_MULTI_ARRAY_TO_ARRAY` | 攤平後的陣列 | 略過該 key，全部找不到時為 `[]` | 保留目前的值 |
| `CALCULATE` | **字串**，例如 `"360"` | 見 [CALCULATE](#calculate) | 保留目前的值 |
| `CURRENT_TIME` | 字串 | — | `""` |
| `FETCH_COOKIE` | 字串 | 保留目前的值 | 保留目前的值 |
| `FETCH_HEADER` | 字串 | 保留目前的值 | 保留目前的值 |
| `FETCH_CURRENT_DATA` | 該 key 原本的型別 | `null` | 保留目前的值 |
| `INITIAL_KEYS` | 字串陣列 | `[]` | — |

`EXTRACT_OBJECTS` 的 JSON_PATH 模式是例外，它處理的是目前的值。

### 只改結果資料

| Pipeline | 目前的值 | 結果資料 |
| --- | --- | --- |
| `DELETE_PATHS` | 不變 | 刪除指定路徑，路徑不存在時略過 |

## 存檔前的正規化

規則的所有 Pipeline 跑完後，會再整理一次才存檔。沒有設定 Pipeline 的規則也會。

| 最終值 | 存進結果的值 |
| --- | --- |
| `null` | `""` |
| `" Ann "` | `"Ann"` |
| `["x", " x ", null, ""]` | `["x"]`，trim 後移除空白與 `null`，再去重 |
| `[1, 1, 2]` | `[1, 2]`，數字也會去重 |
| 含有物件的陣列 | 不變，相同的物件也都保留 |
| `[["a"], ["b"]]` | 內層陣列不整理 |
| 數字、布林、物件 | 不變，物件內的字串也不 trim |

正規化只在**最後**做一次。Pipeline 中途的值可能還有空白與重複項目，需要時請自己用 `REPLACE_REGULAR` 處理。

Header 與 Cookie 不做正規化，最後一律轉成字串，`null` 變成 `""`。陣列會變成 `"[x, y]"` 這種文字，所以最後一步要先轉成單一字串。

## 轉換型 Pipeline

### FIRST_VALUE、LAST_VALUE

取陣列的第一個或最後一個元素，沒有設定欄位。

| 輸入 | `FIRST_VALUE` | `LAST_VALUE` |
| --- | --- | --- |
| `["Ab", "cd"]` | `"Ab"` | `"cd"` |
| `[1, null, "x"]` | `1` | `"x"` |
| `[]` | `""` | `""` |
| `"Ab"` | `"Ab"` | `"Ab"` |

### CONVERT_TO_ARRAY

把目前的值包成一個元素的陣列，沒有設定欄位。`"a"` 變成 `["a"]`。已經是陣列時會多包一層，`["a"]` 變成 `[["a"]]`，所以 SELECT 規則通常不需要它。

### SPLIT_TEXT

用 `separator` 拆字串，每段 trim 並移除空白段。**`separator` 是正規表示式。**

| 輸入 | `separator` | 輸出 |
| --- | --- | --- |
| `"a, b,,a"` | `,` | `["a", "b", "a"]` |
| `["a,b", "c"]` | `,` | `["a", "b", "c"]` |
| `"ab\|c"` | `\\|` | `["ab", "c"]` |
| `"a b  c"` | `\\s+` | `["a", "b", "c"]` |
| `"a b"` | 一個空白 | `"a b"`，空白視為沒設定，不處理 |
| `"a.b"` | `.` | `[]`，`.` 代表任何字元，要寫成 `\\.` |

表中的 `\\` 是 JSON 的寫法，實際的正規表示式只有一個反斜線。

### JOIN_ARRAY_TO_STRING

用 `joinSeparator` 合併字串陣列，可以是空白；沒設定時直接相連。

| 輸入 | `joinSeparator` | 輸出 |
| --- | --- | --- |
| `["a", "b"]` | `/` | `"a/b"` |
| `["a", "b"]` | 沒設定 | `"ab"` |
| `[1, null, "x"]` | `/` | `[1, null, "x"]`，有非字串項目就不合併 |

### COMBINE_TO_STRING

用 `combineToString` 模板把陣列組成字串，以 `{{[0]}}` 取第幾項，從 0 開始。陣列內是物件時可以寫 `{{[0].name}}`。

| 輸入 | 模板 | 輸出 |
| --- | --- | --- |
| `["Ann", "Bob"]` | `{{[0]}}：{{[1]}}` | `"Ann：Bob"` |
| `["Ann"]` | `{{[0]}}：{{[1]}}` | `"Ann：{{[1]}}"`，取不到時保留佔位符 |
| `"Ann"` | `{{[0]}}` | `"Ann"`，不是陣列時不處理 |

### REPLACE_REGULAR

把符合 `pattern` 的內容換成 `replacement`，沒設定 `replacement` 就是刪除。可以用 `$1`、`$2` 引用群組。

| 輸入 | `pattern` | `replacement` | 輸出 |
| --- | --- | --- | --- |
| `"NT$ 1,200"` | `[^\\d.]` | 空 | `"1200"` |
| `"12-34"` | `(\\d+)-(\\d+)` | `$2/$1` | `"34/12"` |
| `"a b"` | `\\s` | `-` | `"a-b"` |
| `"a b"` | 一個空白 | `-` | `"a b"`，空白視為沒設定，不處理 |
| `"a-b"` | `-` | 一個空白 | `"ab"`，空白的 `replacement` 等於刪除 |

要換成 `$` 符號本身時，在 JSON 內寫 `\\$`。`pattern` 語法錯誤會讓規則執行失敗。

### REPLACE_VALUE_MAP

用 `useReplaceValueMap` 指定的替換表查整個字串。假設替換表是 `{"male": "男"}`：

| 輸入 | 輸出 |
| --- | --- |
| `"MALE"` | `"男"`，不分大小寫 |
| `["Male", "foo"]` | `["男", "foo"]`，沒查到的保留原值 |
| `" male "` | `" male "`，前後有空白就查不到 |
| `"male cat"` | `"male cat"`，只比對整個字串，不做部分取代 |

替換表的 key 必須是小寫。詳見 [replace-value-map-pipeline.md](replace-value-map-pipeline.md)。

### CONVERT_TO_CASE

| `convertToCaseType` | `"abc dE"` | `"1abc"` |
| --- | --- | --- |
| `UPPER` | `"ABC DE"` | `"1ABC"` |
| `LOWER` | `"abc de"` | `"1abc"` |
| `FIRST_UPPER` | `"Abc dE"` | `"1abc"`，只看第一個字元 |
| `FIND_FIRST_UPPER` | `"Abc dE"` | `"1Abc"`，找第一個英文字母 |

### CHINESE_CONVERT

`chineseConvert.chineseConvertType` 決定方向：`SIMPLIFIED_TO_TRADITIONAL` 或 `TRADITIONAL_TO_SIMPLIFIED`。`chineseConvert.zhConverterUtilType` 決定用詞：

| `zhConverterUtilType` | 簡轉繁 `"软件"` |
| --- | --- |
| `ZH_CONVERTER_UTIL` | `"軟件"` |
| `ZH_TW_CONVERTER_UTIL` | `"軟體"` |
| `ZH_HK_CONVERTER_UTIL` | `"軟件"` |

`ZH_JP_CONVERTER_UTIL` 用於日文字形。轉換不一定完全正確，例如台灣用詞會把 `"汉字里面"` 轉成 `"漢字裏麵"`，可以在後面加 `REPLACE_REGULAR` 修正。兩個欄位都必填，缺少時規則執行失敗。

### INSERT

在 `insertConfig.position` 插入 `text`。`NTH` 的 `index` 從 1 開始，插在第 `index` 個字元之前。

| 輸入 | `position` | `index` | `text` | 輸出 |
| --- | --- | --- | --- | --- |
| `"abc"` | `START` | 不使用 | `#` | `"#abc"` |
| `"abc"` | `END` | 不使用 | `#` | `"abc#"` |
| `"abc"` | `NTH` | 2 | `#` | `"a#bc"` |
| `"abc"` | `NTH` | 5 | `#` | `"abc"`，超出範圍不處理 |
| `""` | `END` | 不使用 | `#` | `"#"` |

`text` 只有空白時不處理。

### DELETE

從 `deleteConfig.position` 刪除 `length` 個字元。`NTH` 的 `index` 從 1 開始，由第 `index` 個字元往後刪。

| 輸入 | `position` | `index` | `length` | 輸出 |
| --- | --- | --- | --- | --- |
| `"abcde"` | `START` | 不使用 | 2 | `"cde"` |
| `"abcde"` | `END` | 不使用 | 2 | `"abc"` |
| `"abcde"` | `NTH` | 2 | 2 | `"ade"` |
| `"abcde"` | `NTH` | 4 | 9 | `"abc"`，超出時刪到結尾 |
| `"a"` | `END` | 不使用 | 2 | `""` |

### MOVE_CHAR

把第 `moveCharConfig.fromIndex` 個字元移到原本第 `toIndex` 個字元的後面。兩者都從 1 開始，`toIndex = 0` 代表最前面。

| 輸入 | `fromIndex` | `toIndex` | 輸出 |
| --- | --- | --- | --- |
| `"abcde"` | 1 | 3 | `"bcade"` |
| `"abcde"` | 5 | 0 | `"eabcd"` |
| `"abcde"` | 4 | 1 | `"adbce"` |
| `"abcde"` | 9 | 1 | `"abcde"`，超出範圍不處理 |

### TIME_FORMAT

轉換時間字串的格式與時區，`timeFormat.format` 與 `timeFormat.timezones` 必填，缺少時不處理。下表以 `formatParsed = yyyy/MM/dd HH:mm`、`sourceTimezones = ASIA_TOKYO`、`timezones = ASIA_TAIPEI`、`format = yyyy-MM-dd HH:mm` 為例：

| 輸入 | 輸出 |
| --- | --- |
| `"2026/12/09 14:30"` | `"2026-12-09 13:30"` |
| `["2026/12/09 14:30", "昨天"]` | `["2026-12-09 13:30", "昨天"]`，無法解析的保留原值 |
| `" 2026/12/09 14:30 "` | 不變，前後有空白就無法解析 |
| `null` | `"null"` |

時區規則與只有日期的值見 [time-format-pipeline.md](time-format-pipeline.md)。

## 來源型 Pipeline

以下範例假設結果資料為：

```json
{
  "id": "A1", "title": "Book", "price": "1,200", "p": "120", "q": 3,
  "nums": ["10", "20", "x"], "tags": ["a", "b"], "tags2": ["c"],
  "o1": { "n": 1 }, "o2": { "n": 2 }
}
```

### FIXED_VALUE、FIXED_JSON_VALUE

`FIXED_VALUE` 輸出 `fixedValue` 字串。`FIXED_JSON_VALUE` 解析 `fixedJsonValue`：

| `fixedJsonValue` | 輸出 |
| --- | --- |
| `[1,2]` | 陣列 `[1, 2]` |
| `{"a":1}` | 物件 `{"a": 1}` |
| `123` | 數字 `123` |
| `[1,` | 字串 `"[1,"`，格式錯誤時不報錯 |

### CURRENT_DATA_KEY

讀取結果資料的 `currentDataKey`，只能讀到前面的規則已經存好的 key。

| `currentDataKey` | 輸出 |
| --- | --- |
| `title` 或 `$.title` | `"Book"` |
| `$.tags[0]` | `"a"` |
| `$..n` | `[1, 2]` |
| `nope` | `null` |

### EXTRACT_ATTR、EXTRACT_OWN_TEXT

從規則 `selector` 選到的元素重新取值，只適用 SELECT。以 `selector = "a"` 選到下列元素為例：

```html
<a href="/1"> Hi <b>X</b></a><a href="/1">Yo</a><a>  </a>
```

| 方式 | 輸出 |
| --- | --- |
| 不用 Pipeline 的初始值 | `["Hi X", "Yo", ""]` |
| `EXTRACT_ATTR`，`attributeName = href` | `["/1"]`，移除空值並去重 |
| `EXTRACT_OWN_TEXT` | `["Hi", "Yo"]`，不含子元素 `<b>` 的文字 |

- 它們永遠讀 `selector` 選到的所有元素，不管前一個 Pipeline 輸出什麼，所以要放在第一步。先放 `FIRST_VALUE` 再放 `EXTRACT_ATTR`，會重新得到整個陣列。
- 去重與移除空值後，項目數可能少於元素數。需要名稱與連結一一對應時，改用 `EXTRACT_OBJECTS`。
- 屬性值是 HTML 的原始內容，相對網址不會自動補上網域。

### EXTRACT_OBJECTS

把每個元素或 JSON 項目轉成一個物件，輸出物件陣列。範例見[表格轉成物件陣列](#表格轉成物件陣列)，完整規則見 [extract-objects.md](extract-objects.md)。

| `mode` | 資料來源 |
| --- | --- |
| `SELECT` | 規則 `selector` 選到的元素，不看目前的值 |
| `JSON_PATH` | 目前的值：陣列逐項轉換，單一值當成一筆，`null` 為 `[]` |

### COMBINE_BY_KEY

用 `combineByKey` 模板組合結果資料。

| 模板 | 輸出 |
| --- | --- |
| `{{id}}-{{$.title}}` | `"A1-Book"` |
| `{{id}}-{{nope}}` | `"A1-{{nope}}"`，找不到或為 `null` 時保留佔位符 |

引用陣列時會變成 `["a","b"]` 或 `[a, b]` 這類文字，請先在該規則用 `JOIN_ARRAY_TO_STRING` 轉成字串。

### MERGE_MULTI_OBJ_TO_ARRAY、MERGE_MULTI_ARRAY_TO_ARRAY

| Pipeline | keys | 輸出 |
| --- | --- | --- |
| `MERGE_MULTI_OBJ_TO_ARRAY` | `o1`、`o2`、`nope` | `[{"n": 1}, {"n": 2}]` |
| `MERGE_MULTI_OBJ_TO_ARRAY` | `id`、`tags` | `["A1", ["a", "b"]]`，陣列不攤平 |
| `MERGE_MULTI_ARRAY_TO_ARRAY` | `tags`、`tags2`、`id` | `["a", "b", "c"]`，不是陣列的 key 略過 |

設定欄位分別是 `mergeMultiObjKeys` 與 `mergeMultiArrayKeys`。

### CALCULATE

計算 `calculateConfig.expression`。變數由 `variablePaths` 從**結果資料**讀取，不是目前的值；輸出一律是字串。

| `expression` | 變數 | 輸出 |
| --- | --- | --- |
| `#p * #q` | `p` = `$.p`、`q` = `$.q` | `"360"` |
| `#sum(#n)` | `n` = `$.nums` | `"30"`，陣列中不是數字的項目會略過 |
| `#roundScale(#divide(#p, 7), 2)` | `p` = `$.p` | `"17.14"` |
| `#p / 7` | `p` = `$.p` | `"17"`，直接用 `/` 會依變數的小數位數捨入，請改用 `#divide` |
| `#p > 100 ? 1 : 0` | `p` = `$.p` | `"1"` |
| `#p + 2` | `p` = `$.nope` | 計算失敗，輸出 `defaultValue` |
| `#ifNull(#p, 0) + 2` | `p` = `$.nope` | `"2"` |
| `#p * 2` | `p` = `$.price` | ⚠ `"1,2001,200"` |
| `#p + 2` | `p` = `$.price` | ⚠ `"1,2002"` |

- 變數不是純數字時（例如含千分位的 `"1,200"`），會被當成文字：`+` 變成相連，`* 整數` 變成重複，而且不會用到 `defaultValue`。請先用 `REPLACE_REGULAR` 只留數字。
- 變數是陣列時不能直接相乘。`["3"]` 要先用 `FIRST_VALUE` 變成 `"3"`，或使用 `#sum(#n)`。
- `defaultValue` 會先當成結果資料的路徑讀取，找不到才當成文字。`"0"` 輸出 `"0"`，`"title"` 則輸出 `"Book"`。沒設定時為 `null`。

可用函式：

| 類別 | 函式 |
| --- | --- |
| 取整 | `#floor(v)`、`#ceil(v)`、`#round(v)`、`#roundScale(v, 小數位數)` |
| 運算 | `#abs(v)`、`#negate(v)`、`#pow(v, 次方)`、`#sqrt(v)`、`#divide(a, b)`、`#modulo(a, b)`、`#percent(部分, 全部)` |
| 範圍 | `#max(a, b)`、`#min(a, b)`、`#clamp(v, 最小, 最大)`、`#between(v, 最小, 最大)` |
| 陣列 | `#sum(list)`、`#avg(list)`、`#count(list)` |
| 比較 | `#isEq`、`#isGt`、`#isGte`、`#isLt`、`#isLte`，參數都是 `(a, b)` |
| 空值 | `#ifNull(v, 預設)`、`#coalesce(a, b, …)`、`#isNull(v)`、`#notNull(v)` |
| 時間 | `#nowMillis()`、`#nowSeconds()` |

### CURRENT_TIME

依 `currentTimeFormatOption.format` 與 `timezones` 輸出現在的時間，例如 `"2026-12-21 03:14"`。缺少任一設定或格式錯誤時為 `""`。

### FETCH_COOKIE、FETCH_HEADER、FETCH_CURRENT_DATA、INITIAL_KEYS

這四個 Pipeline 能不能取到資料，取決於使用的位置：

| Pipeline | 擷取規則 | Header / Cookie 設定 | `EXTRACT_OBJECTS` 子欄位 |
| --- | --- | --- | --- |
| `FETCH_COOKIE`、`FETCH_HEADER` | 這次請求送出的 cookie、header | 取不到，保留目前的值 | 同擷取規則 |
| `FETCH_CURRENT_DATA` | 取不到，保留目前的值，請用 `CURRENT_DATA_KEY` | 爬蟲目前的結果資料 | 上一層的結果資料 |
| `CURRENT_DATA_KEY` | 前面規則的結果 | 同一份設定中前面的 header 或 cookie | 同一筆物件中前面的欄位 |
| `INITIAL_KEYS` | 資料集初始的 key，分頁爬蟲與預覽為 `[]` | `[]` | 同擷取規則 |

- cookie 與 header 的名稱區分大小寫。
- 預覽時沒有結果資料，Header / Cookie 的 `FETCH_CURRENT_DATA` 會保留設定的 `value`。

### DELETE_PATHS

刪除結果資料中的 `deletePaths`，目前的值不變。常用來清掉只供中途計算的 key。範例見[用完就刪的暫存 key](#用完就刪的暫存-key)。

## 常見組合

以下都是完整的擷取規則，可以直接對照輸入與結果。

### 價格轉成純數字並計算總價

```html
<span class="p">NT$ 1,200</span><span class="q">3</span>
```

```json
[
  {
    "seq": 1, "key": "price", "selector": ".p",
    "pipelines": [
      { "seq": 1, "enabled": true, "type": "FIRST_VALUE" },
      { "seq": 2, "enabled": true, "type": "REPLACE_REGULAR", "pattern": "[^\\d.]" }
    ]
  },
  {
    "seq": 2, "key": "qty", "selector": ".q",
    "pipelines": [{ "seq": 1, "enabled": true, "type": "FIRST_VALUE" }]
  },
  {
    "seq": 3, "key": "total",
    "pipelines": [
      {
        "seq": 1, "enabled": true, "type": "CALCULATE",
        "calculateConfig": {
          "expression": "#price * #qty",
          "defaultValue": "0",
          "variablePaths": [
            { "key": "price", "value": "$.price" },
            { "key": "qty", "value": "$.qty" }
          ]
        }
      }
    ]
  }
]
```

資料變化：`["NT$ 1,200"]` → `"NT$ 1,200"` → `"1200"`。

```json
{ "price": "1200", "qty": "3", "total": "3600" }
```

### 取出連結並補上網域

```html
<a class="l" href="/b/1">書</a>
```

```json
[
  {
    "seq": 1, "key": "url", "selector": "a.l",
    "pipelines": [
      { "seq": 1, "enabled": true, "type": "EXTRACT_ATTR", "attributeName": "href" },
      { "seq": 2, "enabled": true, "type": "FIRST_VALUE" },
      {
        "seq": 3, "enabled": true, "type": "INSERT",
        "insertConfig": { "position": "START", "index": 1, "text": "https://example.com" }
      }
    ]
  }
]
```

資料變化：`["書"]` → `["/b/1"]` → `"/b/1"` → `"https://example.com/b/1"`。

```json
{ "url": "https://example.com/b/1" }
```

### 一段文字拆成標籤

```html
<p class="t">奇幻、冒險 / 奇幻</p>
```

```json
[
  {
    "seq": 1, "key": "tags", "selector": ".t",
    "pipelines": [{ "seq": 1, "enabled": true, "type": "SPLIT_TEXT", "separator": "[、/]" }]
  }
]
```

資料變化：`["奇幻、冒險 / 奇幻"]` → `["奇幻", "冒險", "奇幻"]` → 正規化去重。

```json
{ "tags": ["奇幻", "冒險"] }
```

### 多個元素合併成一個字串

```html
<i class="au">Ann</i><i class="au">Bob</i>
```

```json
[
  {
    "seq": 1, "key": "authors", "selector": ".au",
    "pipelines": [{ "seq": 1, "enabled": true, "type": "JOIN_ARRAY_TO_STRING", "joinSeparator": ", " }]
  }
]
```

```json
{ "authors": "Ann, Bob" }
```

### 轉換時間

```html
<p class="d">2026/12/09 14:30</p>
```

```json
[
  {
    "seq": 1, "key": "date", "selector": ".d",
    "pipelines": [
      { "seq": 1, "enabled": true, "type": "FIRST_VALUE" },
      {
        "seq": 2, "enabled": true, "type": "TIME_FORMAT",
        "timeFormat": {
          "formatParsed": "yyyy/MM/dd HH:mm",
          "sourceTimezones": "ASIA_TOKYO",
          "timezones": "ASIA_TAIPEI",
          "format": "yyyy-MM-dd'T'HH:mm:ssXXX"
        }
      }
    ]
  }
]
```

```json
{ "date": "2026-12-09T13:30:00+08:00" }
```

### 沒取到資料時給預設值

同一個 `key` 再寫一條規則，用條件判斷是否為空。

```html
<p>沒有作者</p>
```

```json
[
  {
    "seq": 1, "key": "author", "selector": ".author",
    "pipelines": [{ "seq": 1, "enabled": true, "type": "FIRST_VALUE" }]
  },
  {
    "seq": 2, "key": "author",
    "conditionValue": { "key": "author", "conditionType": "IF_KEY_EMPTY" },
    "pipelines": [{ "seq": 1, "enabled": true, "type": "FIXED_VALUE", "fixedValue": "未知" }]
  }
]
```

```json
{ "author": "未知" }
```

### 表格轉成物件陣列

```html
<table><tr><td class="n">A</td><td class="v">1</td></tr><tr><td class="n">B</td></tr></table>
```

```json
[
  {
    "seq": 1, "key": "rows", "selector": "table tr",
    "pipelines": [
      {
        "seq": 1, "enabled": true, "type": "EXTRACT_OBJECTS",
        "extractObjectsConfig": {
          "mode": "SELECT",
          "fields": [
            { "seq": 1, "key": "name", "selector": ".n" },
            { "seq": 2, "key": "value", "selector": ".v" }
          ]
        }
      }
    ]
  }
]
```

第二列沒有 `.v`，欄位為 `null`，但該筆仍保留。若子欄位加上 `FIRST_VALUE`，缺少的值會是 `""`。

```json
{ "rows": [{ "name": "A", "value": "1" }, { "name": "B", "value": null }] }
```

### 用完就刪的暫存 key

```html
<span class="q">3</span>
```

```json
[
  {
    "seq": 1, "key": "tmp", "selector": ".q",
    "pipelines": [{ "seq": 1, "enabled": true, "type": "FIRST_VALUE" }]
  },
  {
    "seq": 2, "key": "quantity",
    "pipelines": [
      { "seq": 1, "enabled": true, "type": "CURRENT_DATA_KEY", "currentDataKey": "tmp" },
      { "seq": 2, "enabled": true, "type": "INSERT", "insertConfig": { "position": "END", "index": 1, "text": " 本" } },
      { "seq": 3, "enabled": true, "type": "DELETE_PATHS", "deletePaths": ["tmp"] }
    ]
  }
]
```

```json
{ "quantity": "3 本" }
```

## 容易踩到的地方

| 現象 | 原因 | 處理方式 |
| --- | --- | --- |
| 結果是 `["文字"]`，想要 `"文字"` | SELECT 的初始值一定是陣列 | 加 `FIRST_VALUE` |
| 結果出現文字 `"null"` 或 `["null"]` | `null` 進入 `TIME_FORMAT` 或 `SPLIT_TEXT` | 用規則條件 `IF_KEY_NOT_EMPTY` 略過，見下方說明 |
| 加了 `FIRST_VALUE` 仍得到整個陣列 | 後面又接了 `EXTRACT_ATTR` 或 `EXTRACT_OWN_TEXT` | 把這兩個放在第一步 |
| `SPLIT_TEXT` 沒作用或拆得很奇怪 | 分隔符是空白，或是正規表示式的特殊字元 | 空白用 `\\s+`，`.`、`\|` 等字元前面加 `\\` |
| `JOIN_ARRAY_TO_STRING` 沒作用 | 陣列中有非字串的項目 | JSON 數字陣列改用 `COMBINE_TO_STRING` |
| `CALCULATE` 一直輸出預設值 | 變數是陣列，或找不到資料 | 來源規則加 `FIRST_VALUE`，或用 `#ifNull` |
| `CALCULATE` 出現 `"1,2001,200"` | 變數不是純數字 | 來源規則先用 `REPLACE_REGULAR` 只留數字 |
| `REPLACE_VALUE_MAP` 沒作用 | 前後有空白、不是整個字串相符，或替換表 key 有大寫 | 先清理字串，替換表 key 用小寫 |
| 結果出現 `{{…}}` | 模板引用的資料不存在 | 檢查路徑與規則順序 |
| 陣列的數量比網頁上少 | 正規化、`EXTRACT_ATTR`、`EXTRACT_OWN_TEXT` 會去重 | 需要保留重複項目時用 `EXTRACT_OBJECTS` |
| `CURRENT_DATA_KEY` 讀到 `null` | 該 key 的規則排在後面，或被條件略過 | 調整規則的 `seq` |

### 避免 `null` 變成文字

只有 JSON_PATH 路徑不存在、SELECT 的 `selector` 空白，以及 `CURRENT_DATA_KEY` 讀不到資料時會產生 `null`；SELECT 沒選到元素是 `[]`，不受影響。`FIRST_VALUE` 不會處理 `null`，加了也沒用。

做法是拆成兩條規則：第一條只取值，存檔時 `null` 會變成 `""`；第二條加上條件，有值才轉換。以下是 JSON_PATH 規則，來源為 `{}`：

```json
[
  { "seq": 1, "key": "date", "jsonPath": "$.date" },
  {
    "seq": 2, "key": "date", "jsonPath": "$.date",
    "conditionValue": { "key": "date", "conditionType": "IF_KEY_NOT_EMPTY" },
    "pipelines": [
      {
        "seq": 1, "enabled": true, "type": "TIME_FORMAT",
        "timeFormat": { "format": "yyyy-MM-dd", "timezones": "ASIA_TAIPEI" }
      }
    ]
  }
]
```

```json
{ "date": "" }
```
