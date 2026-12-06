# Pipeline 第一步的輸入值

擷取規則會先算好初始值，再依 `seq` 交給已啟用的 Pipelines。Pipeline 本身不負責「沒有輸入時自己去提取」。

| 進入點 | 初始值 |
|---|---|
| SELECT 規則，有 `selector` | 選到元素的 `text()` 陣列（不去重，保留與元素的對應；Jsoup `text()` 本身會壓縮空白） |
| SELECT 規則，無 `selector` | `null` |
| JSON_PATH 規則 | `jsonPath` 取出的值，路徑不存在時為 `null` |
| `EXTRACT_OBJECTS` 欄位（SELECT） | 有 Pipelines 時為元素文字陣列；沒有時單節點回傳字串、缺欄位回傳 `null` |
| `EXTRACT_OBJECTS` 欄位（JSON_PATH） | 該筆來源內 `jsonPath` 取出的值 |
| Cookie / Header | 設定的 `value` |

有無 Pipelines 不影響初始值；全部 Pipelines 執行完後，外層才做一次結果正規化（trim、移除空白、去重；物件陣列不去重）。

## Pipeline 分類

- 來源型：不看輸入，直接產生新值。`EXTRACT_ATTR`、`EXTRACT_OWN_TEXT`、`FIXED_VALUE`、`FIXED_JSON_VALUE`、`CURRENT_DATA_KEY`、`INITIAL_KEYS`、`FETCH_COOKIE`、`FETCH_HEADER`、`FETCH_CURRENT_DATA`、`COMBINE_BY_KEY`、`MERGE_MULTI_OBJ_TO_ARRAY`、`MERGE_MULTI_ARRAY_TO_ARRAY`、`CURRENT_TIME`、`CALCULATE`、`EXTRACT_OBJECTS`（SELECT 模式讀外層元素）。
- 轉換型：只處理目前的值，不會改讀 elements。其餘類型皆屬此類，例如 `REPLACE_VALUE_MAP`、`SPLIT_TEXT`、`FIRST_VALUE`、`COMBINE_TO_STRING`、`REPLACE_REGULAR`。

因此 SELECT 規則把任一轉換型 Pipeline 放在第一步，都會拿到元素文字陣列。

## 行為變更（相較舊版）

舊版 SELECT 規則只要有 Pipeline，初始值就是 `null`，只有 `FIRST_VALUE`、`LAST_VALUE`、`COMBINE_TO_STRING`、`REPLACE_REGULAR` 會自行改讀元素文字，其他轉換型放第一步會得到 `null`。現已統一：

- `CONVERT_TO_ARRAY` 放第一步：由 `[null]` 變為 `[[文字...]]`。
- `REPLACE_REGULAR` 放第一步：原本先 trim、去重再取代，現改為對原始文字取代，去重延到最後正規化。
- 直接呼叫 `ValuePipelineUtils.applyPipelines` 時，需由呼叫端傳入初始值；傳 `null` 不會再自動改讀 `context.elements`。
