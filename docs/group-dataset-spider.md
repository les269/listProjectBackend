# GroupDataset Spider 設定

對應 [前端 issue #66](https://github.com/les269/list-project-angular/issues/66)。

`config.groupDatasetFieldList` 的欄位設定支援 `required: boolean`，省略時為 `false`。
此欄位記錄必填標記，目前不會自動驗證資料內容。

`POST /api/group-dataset/update` 的 `config` 改為 `type: "spider"` 與
`groupDatasetSpiderList`。每筆使用 `spiderId` 指向 `spider_config.spider_id`：

```json
{
  "groupName": "example",
  "config": {
    "type": "spider",
    "byKey": "id",
    "imageSaveFolder": "",
    "autoImageDownload": false,
    "imageByKey": "cover",
    "groupDatasetSpiderList": [
      {
        "seq": 1,
        "spiderId": "detail",
        "label": "詳細資料",
        "isDefault": true,
        "visibleJson": true,
        "visibleUrl": true
      }
    ],
    "groupDatasetFieldList": [],
    "groupDatasetApiList": []
  }
}
```

`GET /api/group-dataset/get`、`GET /api/group-dataset/all` 回傳相同設定。

圖片下載設定統一放在群組 `config`：`autoImageDownload` 為開關（省略預設 `false`），
`imageByKey` 為圖片 URL 的頂層欄位名稱，`imageSaveFolder` 為既有的圖片儲存目錄。
同群組的 Dataset 共用這三項設定。仍由 Dataset 的一般刷新在資料處理完成後觸發，
掃描整個群組，沿用主鍵作為檔名、已存在檔案略過及 `__image_referer` 的行為。
單獨刷新群組不會新增圖片下載步驟；`quick-refresh` 只檢查並下載被刷新那一筆的圖片。

舊資料移轉：升級前先保留各 Dataset 原本的 `autoImageDownload`、`imageByKey`，
將選定設定填入對應群組，再透過 `POST /api/group-dataset/update` 儲存完整群組設定。
若同群組不同 Dataset 設定不一致，需統一選定下載開關與圖片欄位。
舊 Dataset JSON 中這兩個欄位仍可讀取，但會被忽略，重新儲存 Dataset 時不再輸出；
請在重新儲存前完成設定移轉。未設定群組下載開關時不下載圖片。
此變更僅調整 JSON 設定，不變更 SQLite／PostgreSQL 資料表結構，也不自動改寫現有資料庫。

前端將元件與模型改為 Spider 時，選項來源應改為 SpiderConfig，識別值使用
`spiderId`。`visibleJson` 仍表示顯示參數輸入，`visibleUrl` 表示顯示 URL 輸入。

資料集刷新時，`type: "spider"` 使用清單中第一筆 `isDefault: true` 的 Spider。
file、folder、text 來源以主鍵參數執行；pagination 來源使用目標 URL 執行。
批次開始前載入設定、Cookie 與 Header，迴圈內僅執行請求與記憶體處理，
所有新資料最後一次批次儲存。請求間隔使用 SpiderConfig 的 `requestIntervalMs`。
沒有設定預設 Spider 時，只使用已存在的群組資料。

`POST /api/dataset/quick-refresh` 使用必填的 `spiderId`，取代 `scrapyName`；
`quickRefreshType: "params"` 使用 `params`，`"url"` 使用 `url`。
未選擇 Spider 時不執行爬蟲或寫入資料。

快速刷新以爬蟲回傳物件合併既有 JSON，保留未回傳的頂層欄位；回傳 `{}` 不清空
舊資料。請求 `byKey` 須符合群組設定且 `primeKey` 不可為空，儲存時固定使用來源
主鍵。一般清單重新整理（含 `all`）會從資料庫 `primeValue` 補正 JSON 主鍵，
避免舊 JSON 缺少主鍵或自訂欄位覆蓋主鍵後無法識別資料。檔案、資料夾、文字與
分頁的來源篩選規則仍適用，不會因此把所有群組資料加入每個資料集。

這項補正需執行資料集刷新才會更新已儲存的清單；不會恢復先前已被覆蓋的其他欄位。
爬蟲空結果仍可能建立只有主鍵的群組資料，自動重試與成功狀態辨識尚未包含在本次修正。

## 既有 SQLite／PostgreSQL 資料

兩種資料庫都將這份設定存放在 `group_dataset.config` 的 JSON 中，無須新增欄位
或修改資料表。既有 JSON 必須先完成來源對應與遷移；目前尚無自動轉換機制。

Scrapy 功能（`/api/scrapy/*`、`/api/scrapy-pagination/*`、`scrapy_config`、
`scrapy_pagination`）已移除，`GroupDatasetConfigType` 只剩 `spider` 與 `api`。
仍含 `type: "scrapy"` 的群組設定會無法讀取，需先執行遷移。
Scrapy 的 `name` 指向 `scrapy_config`，Spider 的 `spiderId` 指向另一張表，
不可直接替換 JSON 鍵名或假設識別值相同。升級既有群組時：

1. 備份既有 dynamic 資料庫，另存每個群組的舊來源、標籤、排序、預設與顯示選項，
   建立 Scrapy 名稱到 Spider ID 的明確對照。無法對應的來源須保留備份並列為待處理。
2. 手動修改既有群組設定 JSON：
   `type: "scrapy"` 改為 `"spider"`、移除 `groupDatasetScrapyList`，未有
   `groupDatasetSpiderList` 時補空陣列，其他設定保留。
3. 啟動新版後端，建立或確認對應的 SpiderConfig 與 SpiderItem。
4. 將選定的 Spider ID、標籤、排序與顯示選項填入 `groupDatasetSpiderList`，設定預設項目。
5. 呼叫 update API，再讀取群組確認設定；驗證資料集刷新。

不自動轉換既有 Scrapy 的抽取規則。確認不再需要舊資料後，可手動刪除
`scrapy_config`、`scrapy_pagination` 兩張舊表（啟動時不會處理）。

## 分頁 Dataset 來源

`DatasetConfig.scrapyPagination` 已移除（舊 JSON 讀取時忽略），pagination 類型改用
SpiderPagination：

- `spiderPaginationId`：讀取 `spider_pagination_data`，以 `dataId` 為主鍵。未設定時沒有來源資料。
- `spiderPaginationGroupIds`：只讀取這些 groupId 的資料，null 時讀取全部 groupId；不存在的
  groupId 忽略，重複的去除。同一 dataId 出現在多個 groupId 時，取 list 中排在前面的 groupId；
  null 時依 groupId 字串排序取第一筆。只屬於其他 groupId 的主鍵會在一般刷新時從資料集移除，
  單筆刷新時也視為不屬於此資料集。
- `urlKey`：普通 key 或 JSONPath，從分頁資料的 `data` 讀取詳細頁 URL（單元素列表取該元素）。
  有值時以 URL 執行預設 Spider；空白或取不到時改以主鍵執行。
- 一般刷新時先執行分頁爬蟲，範圍為 `spiderPaginationGroupIds`（null 為全部參數組），
  再讀取分頁資料、爬詳細頁：
  - 預設以 `force = false` 執行，依分頁設定的 `updateControl` 判斷每組是否重抓；強制刷新時以 `force = true` 執行。
  - 目前參數組合產生不出的 groupId 略過，不報錯；全部都產生不出時不發出請求，直接讀取已儲存的資料。
  - 分頁爬蟲失敗時整個刷新失敗，不爬詳細頁；已抓到的分頁資料照常保存。
  - 單筆刷新（`quick-refresh`）不執行分頁爬蟲，只讀取已儲存的資料。
- 舊 `scrapyPagination` 名稱無法自動對應，需重新設定 `spiderPaginationId` 與 `urlKey`。
  規格見 [spec/dataset-pagination-group.md](../spec/dataset-pagination-group.md)。

## 強制刷新與失敗處理

一般刷新只爬群組尚未取得的主鍵。以下 API 加上 `force=true` 可重新取得已有的資料：

| API | `force=true` 的行為 |
| --- | --- |
| `GET /api/dataset/refresh`<br>`POST /api/dataset/name-list/refresh` | 分頁爬蟲強制執行，Dataset 來源內的主鍵全部重爬 |
| `GET /api/dataset/group/refresh` | 彙整群組內所有 Dataset 來源的主鍵，重複的只爬一次（有 URL 的優先），再重建所有 Dataset。不執行分頁爬蟲，使用已儲存的分頁資料 |
| `GET /api/group-dataset/refresh` | `api` 類型群組：更新資料並刪除 API 已不回傳的資料。其他類型不動作，任務結果為「不是 API 群組，資料由 dataset 刷新時補齊」 |

- 結果合併到既有資料：同名欄位以新結果為準，擷取不到時寫入空值；爬蟲沒有回傳的欄位保留。
- `all` 類型沒有自己的來源，只重建清單，不爬取。
- 已存在的圖片不重新下載。
- 同群組的其他 Dataset 不會因單一 Dataset 強制刷新而重建，需各自刷新。
- `api` 群組必須每個 API 都成功且有資料才會更新與刪除；有任何一個失敗、停用、沒有資料或設定不存在，
  任務即失敗，群組資料不變。刪除不分資料來源，以快速刷新或編輯加入、API 沒有回傳的資料也會刪除。

### 爬取失敗（一般與強制刷新相同）

| 情況 | 處理 |
| --- | --- |
| 查無資料：HTTP 404 / 410，或前面步驟沒有取得組成網址所需的值 | 繼續下一筆。已有群組資料時保留原資料；沒有時照樣儲存，避免每次刷新都重爬 |
| 其他錯誤（逾時、其他 HTTP 錯誤、擷取錯誤）與驗證頁 | 停止。儲存已完成的資料，不重建 `dataset_data`、不下載圖片，任務為 `FAILED` |

有未成功的主鍵時寫入一行 WARN log，主鍵為 JSON 陣列：

```text
刷新資料集 anime-2024 有未成功的主鍵，groupName=anime，查無資料=["a"]，失敗=["b"]，未執行=["c","d"]
```

只重爬這些主鍵：將 log 的陣列作為 body 呼叫 `POST /api/group-dataset-data/delete-list?groupName=anime`，
再執行一般刷新。強制刷新中斷後不需要從頭重爬，刪除「失敗」與「未執行」的主鍵即可接續。

限制：爬取結果在全部爬完或停止時才一次寫入，執行途中程序被終止時，這次的結果會全部遺失。

## 2026-11-25 前端交接核對結果

核對基準為本後端工作目錄（包含未提交變更），不是已部署版本或前端所述的
`HEAD 43ef42b`。未存取前端原始碼、本機資料庫或實際站點。

| 前端核對事項 | 後端現況與限制 |
| --- | --- |
| 群組新欄位 | 已有 `type: "spider"`、`groupDatasetSpiderList`、`spiderId`，並保留 `seq`、`label`、`isDefault`、`visibleJson`、`visibleUrl`。JSON 與持久化序列化往返測試通過；不代表舊資料已遷移。 |
| 預設來源 | Dataset 刷新選取清單陣列中第一筆 `isDefault: true`，不依 `seq` 排序；沒有預設來源時不爬取。`GroupDatasetServiceImpl.refreshApiGroupDataset` 只處理 API 群組；Spider 群組的資料由 Dataset 刷新時補齊，見 [dataset-refresh-flow.md](dataset-refresh-flow.md#不一致-3已處理)。 |
| 快速刷新 | 已使用 `spiderId`；`quickRefreshType: "params"` 將 `params` 傳給主鍵執行，URL 模式傳 `url`。結果合併既有資料並保護主鍵；後端沒有將 `otherSetting.useSpider` 的舊名稱轉為 ID。 |
| 舊識別對應 | 未提供自動對照或轉換；需由了解原抽取規則與新 Spider 設定的人員建立對照。無法對應時應先處理設定，避免直接重新儲存造成關聯遺失。 |
| `INITIAL_KEYS` | 已有執行邏輯，讀取最初的主鍵清單；跨步驟、空 URL、`EXTRACT_OBJECTS` 子欄位均可使用。URL 執行與預覽未提供初始主鍵，取得 `[]`。 |
| 直接爬取回應 | `use-url`／`use-prime-key` 從 `{}` 累積結果並回傳 `result.jsonString()`，沒有額外 envelope 或再次 JSON 編碼。Controller 的 Java 回傳型別仍為 `String`，未明定 `produces = application/json`；HTTP Content-Type 與前端預設 JSON 解析仍需整合驗收。 |
| 已刪除 Spider | 執行入口查無設定時拋 `LsbException`，HTTP 404；錯誤 body 為訊息文字。群組儲存尚未驗證引用的 ID 是否存在。 |
| 主鍵數量 | `primeKeySize` 有設定欄位，但執行入口尚未檢查數量是否相符，也沒有完整的 null／空陣列驗證。 |
| URL 專用 Spider | `isUrlBased: true` 時，主鍵執行會回 HTTP 400 與訊息文字；群組的 `visibleJson` 尚未與此設定交叉驗證。 |
| 刪除防護 | Item／Config 的 delete 直接呼叫 repository，沒有伺服器端綁定檢查。`/api/spider-item/in-use` 實際檢查項目是否存在；查綁定應用 `/api/spider-mapping/in-use-by-spider-item-id`，但先查再刪仍不能防止競態。 |
| 解除綁定補號 | mapping delete 在三個參數皆符合時刪除指定資料，並於同一筆交易內將該 Spider 的剩餘 `executionOrder` 依原順序從 0 連續補號；找不到指定資料時不變更。`update-list` 仍只 saveAll，沒有重建整份清單的語意。 |
| `skipWhenUsingUrl` | URL 模式只在首次處理 URL 前判斷並跳過標記項目；首次項目處理後，後續項目不再依此旗標跳過。並非「URL 模式一律跳過」。 |
| 測試 trace | 現有預覽只回擷取結果，未找到每個步驟的結構化 trace 回應契約。執行失敗會寫後端 log 並繼續（`use-url`、`use-prime-key`、快速刷新；批次刷新見[強制刷新與失敗處理](#強制刷新與失敗處理)），呼叫端可能得到部分結果或 `{}`；前端不可把所有成功回應都當成完整爬取成功。 |
| URL 的 Unix 毫秒 `time` | 已提供 `CALCULATE` 運算式 `#nowMillis()`，寫入 `time` 後可在下一步 URL 使用 `{{$.time}}`。這與資料更新時間 `@UpdateTimestamp` 無關，設定範例見下節。 |

主要程式依據：

- `entity/dynamic/dataset/GroupDatasetConfig.java`、`GroupDatasetSpider.java`
- `service/dataset/DatasetServiceImpl.java`、`GroupDatasetServiceImpl.java`
- `controller/spider/SpiderController.java`、`SpiderItemController.java`
- `service/spider/SpiderServiceImpl.java`、`SpiderItemServiceImpl.java`、`SpiderConfigServiceImpl.java`、`SpiderMappingServiceImpl.java`
- `utils/ValuePipelineUtils.java`、`config/GlobalDefaultExceptionHandler.java`

上述 Java 路徑皆相對於 `src/main/java/com/lsb/listProjectBackend/`。

本次驗證命令：

```powershell
.\gradlew.bat test --tests '*GroupDatasetSpiderContractTest' --tests '*GroupDatasetSpiderRefreshTest' --tests '*SpiderInitialKeysTest' --tests '*SpiderEmptyUrlTest' --tests '*SpiderFailureContinuationTest' --tests '*SpiderBatchExecutionTest' --offline
```

首次核對結果：33 項測試，31 項通過、2 項失敗。失敗為
`rejectsOldScrapyTypeAfterSwitchToSpider`（enum 仍接受 `scrapy`）與
已移除的遷移 SQL 測試（資料遷移改為手動處理）。首次核對未變更執行程式、未執行資料遷移、未驗證 PostgreSQL
或 HTTP 端到端往返；前端提到的另份 11 項核對文件未提供全文，不能宣稱已逐條驗收。

後續主鍵保護修正：`GroupDatasetSpiderRefreshTest` 共 14 項通過，涵蓋快速刷新
空結果／衝突主鍵的合併、錯誤 key／null 結果拒絕，以及 file／folder／text／all
清單主鍵補正。執行命令為 `.\gradlew.bat test --tests '*GroupDatasetSpiderRefreshTest' --offline`；
未重新執行全部測試，前述兩項既有失敗未在此次處理。

## 空 URL 初始化與 URL 時間參數

`SpiderExecutionService.executeRequest` 收到 null、空字串或純空白 URL 時，不建立
HTTP 連線，也不等待請求間隔，直接執行擷取規則及 pipeline。`JSON_PATH` 使用
`{}`，`SELECT` 使用空 HTML；規則仍受 condition 控制，pipeline 也須啟用。

例如在主鍵執行流程中，將初始化項目的 `itemSetting` 設為：

```json
{
  "url": "",
  "urlType": "BY_PARAMS",
  "mode": "JSON_PATH",
  "skipWhenUsingUrl": false,
  "extractionRuleList": [
    {
      "key": "time",
      "jsonPath": "$.missing",
      "pipelines": [
        {
          "type": "CALCULATE",
          "enabled": true,
          "seq": 1,
          "calculateConfig": {
            "expression": "#nowMillis()",
            "variablePaths": []
          }
        }
      ]
    }
  ]
}
```

下一個項目使用 `urlType: "BY_PARAMS"` 與
`url: "https://example.com/api?time={{$.time}}"`，即可帶入初始化時產生的
Unix 毫秒整數字串。`#nowMillis()` 取後端當下時間，不受時區影響；需要秒數時才用
`#nowSeconds()`。同一次流程要共用時間，應引用已存的 `time`，避免重複計算。

注意：`use-url` 入口目前會把傳入 URL 套到第一個未跳過的項目，覆蓋該項目的
設定 URL。因此，傳入非空 URL 時，即使第一項設定為空 URL，仍會發請求；目前不能
保證這個入口在使用傳入 URL 前先跑一個不發請求的初始化步驟。
`skipWhenUsingUrl: true` 會跳過整個項目及其 pipeline，也不能用來達成先初始化。
上述範例適用主鍵流程；若需求是 URL 入口也必須先初始化，仍需調整執行流程。
