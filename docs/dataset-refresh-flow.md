# Dataset 刷新流程

這份文件是 dataset 刷新的地圖：先講兩種資料的關係，再講每個刷新入口會走哪些步驟。
API 參數見 [api-reference.md](api-reference.md)，爬蟲失敗的細節見 [group-dataset-spider.md](group-dataset-spider.md)，
背景任務與鎖見 [spider-job.md](spider-job.md)。

## 兩種資料

| | 群組資料 `group_dataset_data` | Dataset 清單 `dataset_data` |
|---|---|---|
| 內容 | 每個主鍵的完整資料（json），同一群組的 dataset 共用 | 一個 dataset 要顯示的資料列 |
| 主鍵 | `groupName` + `primeValue`（值為群組 `byKey` 欄位） | `datasetName`，整份清單存成一筆 |
| 來源 | API 群組：呼叫 API；Spider 群組：以預設 Spider 爬取 | 從群組資料挑出屬於來源的主鍵，再套過濾與欄位 |

可以把群組資料想成「快取」，dataset 想成「檢視」：dataset 自己只決定有哪些主鍵、怎麼顯示，
資料內容都在群組資料裡。同一主鍵被多個 dataset 用到時，群組資料只有一份。

## 刷新的四個步驟

```text
 1. 讀來源                2. 補群組資料              3. 組清單                 4. 下載圖片
 DatasetSourceReader  →  DatasetSpiderCrawler  →  DatasetRowBuilder  →  downloadImages
 這個 dataset 有哪些主鍵    缺的主鍵拿去爬，存回群組     挑出屬於來源的主鍵，        群組設定開啟自動下載時，
                          （force 時全部重爬）       套用過濾與欄位              只下載還沒有的圖片
```

步驟 1 之前還有兩個準備動作，哪些入口會做見下方[刷新入口](#刷新入口)：

- `groupDatasetService.refreshApiGroupDataset`：API 群組會呼叫全部 API 並更新群組資料；Spider 群組不做任何事，
  它的資料由步驟 2 補齊（見[不一致 3](#不一致-3已處理)）。
- `DatasetFilingService.doFiling`：有開歸檔時，把檔案依 `filingRegular` 移進同名資料夾。

### 1. 讀來源（`DatasetSourceReader`）

| Dataset 類型 | 主鍵從哪來 | 備註 |
|---|---|---|
| `file` | `filePath` 底下的檔名（不含副檔名），有歸檔時包含第一層資料夾內的檔案 | 路徑不存在時整個 dataset 不更新 |
| `folder` | `folderPath` 底下的資料夾名，有歸檔時取第二層 | 同上 |
| `text` | `spiderText` 每一行以逗號分隔，第一個值為主鍵 | 其餘值一起當爬蟲參數 |
| `pagination` | 分頁資料的 `dataId`，有 `urlKey` 時一併取出詳細頁 URL | 只讀 `spiderPaginationGroupIds` 的資料 |
| `all` | 沒有自己的來源，使用群組的全部資料 | 不爬取 |

結果是 `DatasetSource`：主鍵 → 爬取目標（`SourceTarget`），file / folder 另外記下主鍵對應的檔案，供 `path`、`fileName`、`fileSize` 欄位使用。

### 2. 補群組資料（`DatasetSpiderCrawler.crawlAndSave`）

- 只有 Spider 群組、且有預設 Spider 時才爬；API 群組直接跳過這步。⚠️ [不一致 4](#不一致-4設計如此)
- 一般刷新只爬群組資料裡還沒有的主鍵；`force=true` 時來源的主鍵全部重爬。
- 有 URL 的目標以 URL 執行 Spider，否則以主鍵執行。
- 爬完後重新讀一次群組資料再合併：爬蟲可能跑很久，期間其他 dataset 可能已寫入。
- 合併規則：爬蟲有回傳的欄位覆蓋舊值（包含空值），沒回傳的欄位保留。
- 失敗處理：查無資料（404 / 410、網址組不出來）不停止；其他錯誤停止整批，先存已完成的部分，
  記錄沒成功的主鍵後拋出 `DATASET_REFRESH_STOPPED`，這時不會重建清單。詳見
  [group-dataset-spider.md](group-dataset-spider.md#強制刷新與失敗處理)。

### 3. 組清單（`DatasetRowBuilder`）

對每一筆屬於來源的群組資料：

1. 複製 json，補上主鍵欄位
2. 套用 `extractionConditions` 過濾，不符合的略過
3. 依序套用群組共用欄位與 dataset 欄位（同 key 以 dataset 欄位為準）
4. 再補一次主鍵，自訂欄位不能改掉主鍵

只處理記憶體中的資料，不修改群組資料本身。

## 刷新入口

| 入口 | API | 範圍 | 步驟 |
|---|---|---|---|
| 單一 dataset | `GET /api/dataset/refresh?name=&force=` | 一個 dataset | `refreshApiGroupDataset`、歸檔，再走四步；pagination 類型在步驟 1 前先以相同 `force` 執行分頁爬蟲 |
| 多個 dataset | `POST /api/dataset/name-list/refresh?force=` | 每個 dataset 各自一個背景任務 | 同單一 dataset |
| 群組內 dataset（一般） | `GET /api/dataset/group/refresh?groupName=` | ⚠️ 只有 `all` 類型的 dataset（[不一致 1](#不一致-1)） | `refreshApiGroupDataset` 後跳過步驟 1、2，直接以群組全部資料組清單；`all` 類型沒有檔案，所以不歸檔 |
| 群組內 dataset（強制） | `GET /api/dataset/group/refresh?groupName=&force=true` | ⚠️ 群組內所有 dataset（[不一致 1](#不一致-1)） | `refreshApiGroupDataset`、每個 dataset 歸檔，再走四步；所有 dataset 的主鍵合併後只爬一次，同一主鍵有 URL 的優先；⚠️ 不執行分頁爬蟲（[不一致 2](#不一致-2維持現狀)） |
| 單筆快速刷新 | `POST /api/dataset/quick-refresh` | 一個主鍵 | 同步執行，不是背景任務；以指定的 Spider 爬這一筆、更新群組資料，只替換清單中的這一列；不歸檔，也不呼叫 `refreshApiGroupDataset` |
| 群組資料（一般） | `GET /api/group-dataset/refresh?groupName=` | API 群組 | 只做 `refreshApiGroupDataset`，不動任何 dataset 清單；Spider 群組不動作，任務結果為「不是 API 群組，資料由 dataset 刷新時補齊」 |
| 群組資料（強制） | `GET /api/group-dataset/refresh?groupName=&force=true` | API 群組 | `syncApiGroupDataset`：API 必須全部成功，並刪除 API 已不回傳的主鍵；Spider 群組同上不動作 |

### 各入口做了哪些事

⚠️ 標示的格子是和其他入口不一致、而且沒有明確理由的地方，編號對應下方[目前不一致的地方](#目前不一致的地方)。

| 入口 | `refreshApiGroupDataset` | 歸檔 | 分頁爬蟲 | 處理哪些 dataset | 爬哪些主鍵 | 下載圖片 |
|---|---|---|---|---|---|---|
| 單一 dataset，一般 | ✓ | ✓ | ✓ `force=false` | 指定的一個 | 群組資料還沒有的 | 群組全部 |
| 單一 dataset，強制 | ✓ | ✓ | ✓ `force=true` | 指定的一個 | 來源全部 | 群組全部 |
| 群組內，一般 | ✓ | 不需要（只有 `all`） | 不需要（只有 `all`） | ⚠️1 只有 `all` 類型 | ⚠️1 不爬 | 群組全部 |
| 群組內，強制 | ✓ | ✓ | ⚠️2 ✗ | ⚠️1 所有類型 | 所有 dataset 的來源全部 | 群組全部 |
| 單筆快速刷新 | ✗ | ✗ | ✗ | 指定的一個 | 指定的一筆，用指定的 Spider | 只有這一筆 |

單筆快速刷新的差異是刻意的：它只處理一筆、要即時回應，所以不做整批的準備動作。

### 背景任務與鎖

除了單筆快速刷新，其他入口都是背景任務。鎖的範圍：

- dataset 刷新鎖 `DATASET:<name>`，pagination 類型再加 `PAGINATION:<id>`。
- 群組刷新（兩種群組入口都是）鎖 `GROUP:<groupName>` 加上群組內所有 `DATASET:<name>`。
- 單筆快速刷新不佔鎖，但該 dataset 或群組正在刷新時會被拒絕。

## 程式位置

| 類別 | 負責 |
|---|---|
| `SpiderJobLaunchServiceImpl` | 把刷新包成背景任務並決定鎖，依 `force` 選擇要呼叫的方法 |
| `DatasetServiceImpl` | 各入口的流程，把下面四個類別串起來 |
| `DatasetSourceReader` | 步驟 1：讀來源、查分頁資料 |
| `DatasetFilingService` | 歸檔，只動檔案系統 |
| `DatasetSpiderCrawler` | 步驟 2：爬取、合併、存回群組資料 |
| `DatasetRowBuilder` | 步驟 3：組成 dataset 清單 |
| `GroupDatasetServiceImpl` | API 群組的 `refreshApiGroupDataset`、`syncApiGroupDataset` |

## 目前不一致的地方

| 編號 | 內容 | 狀態 |
|---|---|---|
| 1 | 群組內 dataset 的一般與強制刷新範圍不同 | 未決定 |
| 2 | 強制刷新群組內 dataset 不執行分頁爬蟲 | 維持現狀 |
| 3 | 群組資料刷新只對 API 群組有作用 | 已處理 |
| 4 | API 群組的 dataset 不會爬取 | 設計如此 |

### 不一致 1

**群組內 dataset 的一般與強制刷新，處理的範圍不同。**

- 一般（`refreshDataByGroup`）只處理 `all` 類型，用群組現有資料重組清單，不爬取。
- 強制（`forceRefreshDataByGroup`）處理所有類型，會讀來源、爬取、重組清單。
- 狀態：未決定。
- 影響：同一個 API 只差在 `force`，但做的事完全不同。單一 dataset 的一般與強制只差在爬哪些主鍵，群組的卻連範圍都變了。
- 程式位置：
  - [SpiderJobLaunchServiceImpl](../src/main/java/com/lsb/listProjectBackend/service/spider/SpiderJobLaunchServiceImpl.java) 的 `launchDatasetGroupRefresh`：依 `force` 選擇 `forceRefreshDataByGroup` 或 `refreshAllTypeDatasets`。
  - [DatasetServiceImpl](../src/main/java/com/lsb/listProjectBackend/service/dataset/DatasetServiceImpl.java) 的 `refreshDataByGroup`：開頭用 `findByGroupNameAndType(groupName, "all")` 只查 `all` 類型。
  - [DatasetServiceImpl](../src/main/java/com/lsb/listProjectBackend/service/dataset/DatasetServiceImpl.java) 的 `forceRefreshDataByGroup`：用 `findByGroupName` 查全部類型。
- 如果統一：一般也處理所有類型、只爬群組資料還沒有的主鍵，和單一 dataset 的規則一致。代價是一般群組刷新會變慢，而且開始讀檔案與爬取。

### 不一致 2（維持現狀）

**強制刷新群組內 dataset 時，不會先執行分頁爬蟲。**

- 狀態：維持現狀，不補。
- 單一 dataset 刷新會先以相同 `force` 執行分頁爬蟲，再讀分頁資料。
- 群組強制刷新直接讀現有的分頁資料，所以新出現的分頁項目不會被爬到。
  **需要最新分頁清單時，先執行分頁爬蟲（`execute-pagination`），再強制刷新群組。**
- 不補的原因：
  - 群組內多個 dataset 可能共用同一個分頁設定。若各自執行分頁爬蟲，同一個分頁會被強制爬兩次以上；
    要避免就得依 `spiderPaginationId` 合併，groupIds 取聯集（有一個是全部就跑全部）。
  - 合併後若有多個分頁設定，逐一呼叫分頁爬蟲等於在迴圈中存取資料庫，違反強制規則；
    需要在 `SpiderPaginationExecutionService` 另外做批次執行的方法，群組的鎖也要加上各個 `PAGINATION:<id>`。改動範圍大，效益有限。
- 程式位置：
  - [DatasetServiceImpl](../src/main/java/com/lsb/listProjectBackend/service/dataset/DatasetServiceImpl.java) 的 `refreshData`：`case pagination` 先呼叫 `spiderService.executePaginationGroups`。
  - [DatasetServiceImpl](../src/main/java/com/lsb/listProjectBackend/service/dataset/DatasetServiceImpl.java) 的 `forceRefreshDataByGroup`：直接呼叫 `datasetSourceReader.findPaginationRows(datasets)`，前面沒有執行分頁爬蟲。
- 相關的現有行為：分開刷新兩個共用分頁的 dataset 時，各自都會執行一次分頁爬蟲（有分頁鎖，不會同時執行）；
  `name-list/refresh` 一次送出共用分頁的 dataset 時回傳 409 `SPIDER_JOB_BATCH_CONFLICT`，不會重複爬。

### 不一致 3（已處理）

**群組資料刷新只對 API 群組有作用，但名稱看不出來。**

- 狀態：已處理，方法改名為 `refreshApiGroupDataset`，和 `syncApiGroupDataset` 一致。
- Spider 群組不在這裡處理：群組自己不知道該爬哪些主鍵（主鍵來自各 dataset 的來源），群組資料裡也沒有詳細頁 URL。
  Spider 群組的資料由 dataset 刷新的步驟 2 補齊；要整個群組重爬，用強制刷新群組內 dataset。
- `GET /api/group-dataset/refresh` 對 Spider 群組不動作，任務結果為「不是 API 群組，資料由 dataset 刷新時補齊」。
- 程式位置：[GroupDatasetServiceImpl](../src/main/java/com/lsb/listProjectBackend/service/dataset/GroupDatasetServiceImpl.java) 的 `refreshApiGroupDataset`、`syncApiGroupDataset`：開頭判斷不是 API 群組就直接回傳。

### 不一致 4（設計如此）

**API 群組的 dataset 不會爬取。**

- 狀態：設計如此，不改。
- 步驟 2 只處理 Spider 群組，API 群組的資料只來自 API；`force=true` 對 API 群組的 dataset，除了 pagination 類型的分頁爬蟲之外沒有額外作用。
- 程式位置：[DatasetSpiderCrawler](../src/main/java/com/lsb/listProjectBackend/service/dataset/DatasetSpiderCrawler.java) 的 `crawlAndSave`：開頭判斷 `groupConfig.getType() == spider` 才取預設 Spider，否則直接回傳。
- 這比較接近設計如此，不是錯誤；但 `force` 參數在這種情況下看起來有效、實際上沒有差別，容易誤會。
