# Dataset 分頁來源的 groupId 篩選與分頁爬蟲規格

## 背景

`DatasetConfig.type = pagination` 的資料集，以 `spiderPaginationId` 讀取 `spider_pagination_data`，`dataId` 作為資料集的主鍵。目前會讀取該分頁設定的**全部 groupId**，無法只取其中幾組。

同一個 `dataId` 可能出現在多個 groupId，例如同一個作品同時在「排行榜」和「新作」兩組。現行規則是「保留第一筆」，但「第一筆」取決於 DB 回傳的順序，沒有保證。

歷史脈絡：`spiderPaginationId` 是 2026-11-30 移除 Scrapy 時，從舊的 `scrapyPagination`（String）一對一替換而來。舊的 Scrapy 分頁沒有 group 的概念，所以 `DatasetConfig` 從來沒有 group 篩選，並不是刻意只支援單一 group。`POST /api/spider/execute-pagination` 的單一 `groupId` 是「只重爬某一組」的操作，跟資料集要讀取哪些 group 是不同的需求。

## 欄位

`DatasetConfig` 新增：

```java
/** pagination 類型：只讀取這些 groupId 的分頁資料；null 時讀取全部 groupId。 */
private List<String> spiderPaginationGroupIds;
```

- 存在 `dataset.config` 的 JSON 中，**不需要改動 DB schema**。
- 一開始就用 list，不用 String。之後才把 String 改成 list 的話，已儲存的 `"2026"` 會無法反序列化成 `List`。
- 只對 `pagination` 類型有效，其他類型忽略。

## 規則

### 1. null 代表全部

`null` 時讀取全部 groupId，與現行行為相同，既有資料集不受影響。

不會有空 list：前端沒有選取任何 group 時送 `null`。

### 2. 只讀取指定的 groupId

有值時只讀取 list 中的 groupId。這個篩選決定了**資料集包含哪些主鍵**，不只是 URL 的來源：

- 一般刷新：只有這些 group 的 `dataId` 會成為待爬目標，已存在的群組資料也只保留這些主鍵。
- 單筆刷新（`quickRefreshSource`）：主鍵必須出現在這些 group 中，才算屬於此資料集。

### 3. 重疊時依 list 順序決定優先權

同一個 `dataId` 出現在多個指定的 group 時，**取 list 中排在前面的 group** 的那一筆，用來讀取 `urlKey`。

- 例如 `["ranking", "new"]`：兩組都有的 `dataId`，用 `ranking` 的資料。
- `null`（全部 group）時沒有指定順序，依 groupId 字串排序決定，和 `GET /api/spider-pagination-data/group-ids` 的順序一致。這也讓現行「保留第一筆」從不保證順序變成可預測的結果。
- 同一個 group 內 `dataId` 不會重複，因為主鍵是 `(spiderPaginationId, groupId, dataId)`。

### 4. 不存在的 groupId 直接忽略

指定的 groupId 在 `spider_pagination_data` 中沒有資料時，不報錯，只是讀不到那組的資料。

原因：groupId 由 `groupIdTemplate` 依參數動態產生，可能只是還沒爬，或參數設定改了之後不再產生。儲存設定時也不檢查。

### 5. list 內重複的 groupId

去除重複，保留第一次出現的位置，不影響結果。

## 查詢方式

遵守「不在迴圈中存取 DB」的規則，一次查詢後在記憶體中處理：

- `null`：沿用 `findAllBySpiderPaginationId`。
- 有值：新增 `findAllBySpiderPaginationIdAndGroupIdIn(spiderPaginationId, groupIds)`，使用 `group_id IN (:groupIds)`。
- 查回來的資料依「groupId 在 list 中的位置」排序（`null` 時依 groupId 字串排序），再依序放進 `LinkedHashMap`，已存在的 `dataId` 跳過。

## 刷新時先執行分頁爬蟲

目前 Dataset 刷新只讀取已儲存的分頁資料，分頁爬蟲要另外呼叫 `POST /api/spider/execute-pagination`。改為**一般刷新時先執行分頁爬蟲，再讀取分頁資料、爬詳細頁**。

### 流程

`DatasetServiceImpl.refreshData` 在 pagination 類型的 `doSpider` 之前：

1. 對 `spiderPaginationId` 執行分頁爬蟲，範圍是 `spiderPaginationGroupIds`：
   - `null`：執行全部參數組，與 `execute-pagination` 不帶 `groupId` 相同。
   - 有值：只執行產生這些 groupId 的參數組。
2. 分頁爬蟲完成後，照本規格的讀取規則讀取分頁資料，接著爬詳細頁，後續流程不變。

### 只執行指定的 groupId

`SpiderPaginationExecutionService` 目前只接受單一 `targetGroupId`。新增接受多個 groupId 的執行方式：

- 參數組合展開後，用 `groupIdTemplate` 算出每組的 groupId，只保留在 `spiderPaginationGroupIds` 中的組合。
- 既有資料一次讀取這些 groupId 的資料（同樣用 `IN` 查詢），之後的比對、更新控制、清理都只針對這些 group。
- **產生不出的 groupId 直接略過，不報錯**，與規則 4 一致。這和 `execute-pagination?groupId=` 的行為不同，那支 API 產生不出時回傳 400，維持不變。
- 全部 groupId 都產生不出時，不發出任何請求，直接讀取已儲存的資料繼續刷新。

### 更新控制

用 `force = false` 執行，依分頁設定的 `updateControl` 判斷每組是否需要重抓。最近才成功抓過的 group 會跳過，不會每次刷新都重爬全部分頁。

### 鎖

分頁爬蟲的鎖是 `PAGINATION:{spiderPaginationId}`。Dataset 刷新在任務內執行分頁爬蟲，所以也要佔用這個鎖，避免和單獨執行的分頁爬蟲同時跑同一份設定：

- `launchDatasetRefresh`、`launchDatasetListRefresh`：pagination 類型且有 `spiderPaginationId` 的 dataset，`lockKeys` 加上 `PAGINATION:{spiderPaginationId}`。送出時一次讀取所有 dataset 的設定。
- 分頁爬蟲正在執行時刷新 dataset，回傳 409；dataset 刷新中時執行同一份分頁爬蟲，也回傳 409。
- **同一批送出的 dataset 共用同一個 `spiderPaginationId`**（`name-list/refresh`）：目前 `submit` 只檢查和進行中任務的衝突，不檢查同一批之間的衝突，兩個任務會同時跑同一份分頁爬蟲。`submit` 要補上同一批內 `lockKeys` 重複時回傳 409 的檢查。
- `launchDatasetGroupRefresh` 只處理 `all` 類型，不受影響。

### 失敗處理

分頁爬蟲失敗時（網路錯誤、遇到驗證頁等），**整個刷新任務失敗**，不繼續爬詳細頁：

- 分頁爬蟲本身會保存已抓到的部分結果，遇到驗證頁時照常寫入 `CHALLENGE_REQUIRED` 通知。
- 任務狀態為 `FAILED`，錯誤訊息沿用分頁爬蟲的訊息。
- 原因：使用者選擇刷新時先爬分頁，就是要用最新的清單。用舊清單繼續爬，可能漏掉新項目，而且使用者不容易發現。

### 不執行分頁爬蟲的情況

- **單筆刷新**（`quick-refresh`）：只處理一筆主鍵，不執行分頁爬蟲，照舊讀取已儲存的資料。
- `spiderPaginationId` 空白：沒有來源，與現行相同。

### 任務結果訊息

`DATASET` 任務成功時的 `message` 從「已刷新」改為包含分頁筆數，例如「分頁 12 筆，已刷新」，方便確認分頁爬蟲有沒有抓到資料。

## 使用上的注意

- groupId 是動態產生的，例如每年一組。指定 `["2025", "2026"]` 之後，新出現的 `2027` 不會自動加入，要手動加。需要自動包含新 group 時，請保持 `null`。
- 指定 group 後，原本屬於其他 group 的主鍵會在下次一般刷新時從資料集移除，與現行「來源中不存在的主鍵會被移除」的規則一致。

## 前端影響

前端在 [list-project-angular](https://github.com/les269/list-project-angular) 另一個 repo：

- pagination 類型的資料集設定新增 groupId 多選，選項來自 `GET /api/spider-pagination-data/group-ids?spiderPaginationId=`。
- 需要能調整順序（決定重疊時的優先權），或至少依選取順序保存。
- 不選代表全部，送 `null`，不要送空 list。

## 測試案例

不依賴開發中的資料庫，以 mock repository 或測試用資料驗證：

| 情境 | 設定 | 預期 |
| --- | --- | --- |
| 全部 group | `null` | 讀取全部 group，呼叫 `findAllBySpiderPaginationId` |
| 指定單一 group | `["2026"]` | 只有 2026 的 dataId 成為主鍵 |
| 重疊，依 list 順序 | `["new", "ranking"]`，兩組都有 `A`，URL 不同 | `A` 使用 `new` 的 URL |
| 重疊，順序相反 | `["ranking", "new"]` | `A` 使用 `ranking` 的 URL |
| 全部 group 的重疊 | `null`，`2025`、`2026` 都有 `A` | 依 groupId 字串排序，用 `2025` 的資料 |
| 不存在的 group | `["2026", "none"]` | 不報錯，只有 2026 的資料 |
| 重複的 group | `["2026", "2026"]` | 與 `["2026"]` 相同 |
| 單筆刷新 | `["2026"]`，主鍵只在 2025 | 不屬於此資料集 |

刷新時執行分頁爬蟲：

| 情境 | 預期 |
| --- | --- |
| `null` | 執行全部參數組，再讀取全部 group |
| `["2026"]`，參數組產生 2025、2026 | 只執行產生 2026 的參數組，只讀取、清理 2026 的既有資料 |
| `["2026", "none"]` | `none` 產生不出，略過不報錯，只執行 2026 |
| 全部 groupId 都產生不出 | 不發出請求，用已儲存的資料繼續刷新 |
| `updateControl` 判斷不需更新 | 不重抓，直接讀取已儲存的資料 |
| 分頁爬蟲拋出例外 | 刷新任務失敗，不執行詳細頁爬蟲 |
| 單筆刷新 | 不執行分頁爬蟲 |
| 分頁爬蟲進行中時刷新 dataset | 409 |
| 同一批兩個 dataset 共用 `spiderPaginationId` | 409，全部不送出 |
| pagination 類型 dataset 的 `lockKeys` | 包含 `DATASET:{name}` 與 `PAGINATION:{spiderPaginationId}` |

## 需要同步更新的文件

- `docs/group-dataset-spider.md`「分頁 Dataset 來源」：加入 `spiderPaginationGroupIds`，把「保留第一筆」改成本規格的優先權規則，並把「不會觸發分頁爬蟲」改成刷新時先執行分頁爬蟲。
- `docs/api-reference.md`：`DatasetConfig.type = "pagination"` 的說明段落，同上。
- `docs/spider-job.md`：dataset 任務的 `lockKeys` 表格加入 `PAGINATION:{spiderPaginationId}`，並說明同一批送出的鎖重複時回傳 409。
