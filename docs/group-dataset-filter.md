# 群組管理 Dataset

Dataset 是群組資料（`group_dataset_data`）經過篩選與整理後的視圖。
群組負責資料與共用整理規則，各 Dataset 只描述要取用哪些資料與專屬欄位。
設定都存放在既有的 JSON 欄位（`dataset.config`、`group_dataset.config`），無須變更資料表。

## 過濾條件

`DatasetConfig` 新增：

| 欄位 | 說明 |
| --- | --- |
| `extractionConditions` | `ExtractionCondition` 陣列，格式與 Spider 擷取規則的條件相同，需全部成立。空白或省略時不過濾。 |

```json
{
  "type": "all",
  "groupName": "anime",
  "extractionConditions": [
    { "conditionType": "EQUALS", "key": "$.year", "value": "2024", "ignoreCase": false }
  ],
  "fieldList": []
}
```

- `key` 為 JsonPath；一般 key（如 `year`）視同 `$.year`。
- 判斷對象是群組資料 json，並已補上群組 `byKey` 主鍵欄位，可用主鍵過濾。
- 所有 Dataset 類型都會套用，時機在來源篩選（檔名、文字清單、分頁 key）之後、自訂欄位之前。
- 條件類型新增 `GREATER_THAN_OR_EQUAL`、`LESS_THAN_OR_EQUAL`：以數字比較（字串數字可），
  值或條件無法轉為數字時不成立；列表任一元素成立即成立。Spider 擷取規則同樣可用。
- `EQUALS`／`NOT_EQUALS` 現在也能比對數字與布林值（以字串形式比較）。

## 共用欄位

`GroupDatasetConfig.commonFieldList` 為 `DatasetField` 陣列，套用到同群組的所有 Dataset：

1. 先套用 `commonFieldList`，再套用 Dataset 的 `fieldList`。
2. key 相同時以 Dataset 欄位為準（該共用欄位略過）。
3. 欄位依序寫入，後面的 `fixedString` 可用 `${key}` 引用前面欄位的結果。
4. 最後以 `primeValue` 補正主鍵欄位，自訂欄位不能改變主鍵。

`all` 類型現在也會套用欄位（先前會忽略 `fieldList`）。整理過程使用群組資料的副本，不會修改群組資料。

## 依群組取得 Dataset

`GroupDatasetTO` 不包含 Dataset；群組與 Dataset 各自以自己的 API 存取。

- `GET /api/dataset/group?groupName=`：回傳 `config.groupName` 相符的所有 Dataset，依名稱排序。
- 新增、修改、刪除使用既有的 `/api/dataset/update`、`/api/dataset/delete`。
- 依群組查詢使用 native SQL `config ->> 'groupName'`，SQLite（3.38+）與 PostgreSQL JSONB 語法相同。

## 群組刷新

`GET /api/dataset/group/refresh?groupName=` 送出背景任務，刷新群組內所有 `all` 類型的 Dataset，任務結束時 `message` 列出已刷新的名稱（見 [爬蟲背景任務](spider-job.md)）：

1. 執行群組資料刷新（`refreshApiGroupDataset`，只對 API 類型群組有作用）。
2. 查詢一次群組資料，在記憶體中為每個 Dataset 過濾與整理。
3. 以 `saveAll` 一次寫入所有 `dataset_data`，最後依群組設定下載圖片。

file、folder、text、pagination 類型需要讀取來源或爬取，仍以 `/api/dataset/refresh` 個別刷新；
或加上 `force=true` 重爬並重建群組內所有 Dataset，見 [強制刷新](group-dataset-spider.md#強制刷新與失敗處理)。

## 驗證

```powershell
.\gradlew.bat test --tests '*DatasetGroupFilterTest' --offline
```
