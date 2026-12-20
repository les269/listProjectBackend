# API 參考文件

本文件依目前工作目錄的 Controller 原始碼整理，包含尚未提交的變更。共 **173 個 API、29 個 Controller**；不包含已移除的舊路由。此為靜態盤點，未啟動服務驗證執行結果。

## 基本資訊

- 開發環境主機：`http://localhost:8081`。
- Context path：`/list-project-backend`。
- 下表路徑已包含 `/api`；完整網址為主機 + context path + 表中路徑。
- 例如：`GET http://localhost:8081/list-project-backend/api/api-config/exist?apiId=example`。
- `Query` 是 URL 查詢參數；`Path` 是路徑變數；`Body` 是請求本文；`Part` 是 multipart 欄位。Body 後方名稱為 Java 參數名稱，不代表 JSON 需要同名外層物件。
- 除另有標註，Query、Path、Body 與 Part 參數均依 Spring 註解預設為必填。物件內部欄位的必填與驗證規則需參照 DTO、Service 與 OpenAPI。
- JSON Body 使用 `Content-Type: application/json`；`List<T>` 對應 JSON 陣列，`Map<K,V>` 對應物件。
- 時間欄位：`Instant` 是 UTC 時間點，JSON 為帶 `Z` 的 ISO 字串（例如 `2026-12-12T01:30:00Z`），送出時也必須帶 `Z` 或 offset，不帶 offset 回傳 400。`LocalDateTime` 只用於牆上時間（排程的 `startTime`），不帶 offset。見 [時間與時區約定](time-zone.md)。
- 回傳欄列出 Java 宣告型別：`void` 表示無回應本文，`ResponseEntity<T>` 的本文為 `T`。`String` 可能是文字或已序列化 JSON，應以實際端點為準，並非統一回應封裝。

## 模組索引

- [共用設定與系統](#common)：46 個 API
- [連線設定](#connection)：12 個 API
- [資料集](#dataset)：26 個 API
- [檔案與磁碟](#file)：9 個 API
- [本機排程任務](#schedule)：8 個 API
- [共用標籤](#share)：9 個 API
- [Spider 爬蟲](#spider)：37 個 API
- [主題](#theme)：28 個 API

<a id="common"></a>

## 共用設定與系統

### CookieListController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/CookieListController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/cookie-list/by-ref-id-and-type` | 查詢資料 (`getByRefIdAndType`) | `Query: refId: String`<br>`Query: type: Global.CookieListMapType` | `CookieListTO` |
| GET | `/api/cookie-list/all` | 查詢清單 (`getAll`) | 無 | `List<CookieListTO>` |
| GET | `/api/cookie-list` | 查詢資料 (`getByCookieId`) | `Query: cookieId: String` | `CookieListTO` |
| POST | `/api/cookie-list/update` | 儲存或更新 (`update`) | `Body: req: CookieListTO` | `void` |
| DELETE | `/api/cookie-list/delete` | 刪除資料 (`delete`) | `Query: cookieId: String` | `void` |

### CookieListMapController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/CookieListMapController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/cookie-list/map/by-id-and-type` | 查詢資料 (`getMapByIdAndType`) | `Query: refId: String`<br>`Query: type: Global.CookieListMapType` | `CookieListMapTO` |
| GET | `/api/cookie-list/map/by-ref-id` | 查詢資料 (`getMapByRefId`) | `Query: refId: String` | `List<CookieListMapTO>` |
| GET | `/api/cookie-list/map/by-type` | 查詢資料 (`getMapByType`) | `Query: type: Global.CookieListMapType` | `List<CookieListMapTO>` |
| POST | `/api/cookie-list/map/update` | 儲存或更新 (`updateMap`) | `Body: req: CookieListMapTO` | `void` |
| DELETE | `/api/cookie-list/map/delete` | 刪除資料 (`deleteMap`) | `Query: refId: String`<br>`Query: type: Global.CookieListMapType` | `void` |
| GET | `/api/cookie-list/map/in-use` | 檢查使用狀態 (`isInUseMap`) | `Query: cookieId: String`<br>`Query: type: Global.CookieListMapType` | `boolean` |
| GET | `/api/cookie-list/map/cookie-in-use` | 檢查使用狀態 (`cookieIsInUse`) | `Query: cookieId: String` | `boolean` |

### HeadersController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/HeadersController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/headers/by-ref-id-and-type` | 查詢資料 (`getByRefIdAndType`) | `Query: refId: String`<br>`Query: type: Global.HeadersMapType` | `HeadersTO` |
| GET | `/api/headers/all` | 查詢清單 (`getAll`) | 無 | `List<HeadersTO>` |
| GET | `/api/headers` | 查詢資料 (`getByHeadersId`) | `Query: headersId: String` | `HeadersTO` |
| POST | `/api/headers/update` | 儲存或更新 (`update`) | `Body: req: HeadersTO` | `void` |
| DELETE | `/api/headers/delete` | 刪除資料 (`delete`) | `Query: headersId: String` | `void` |

### HeadersMapController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/HeadersMapController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/headers/map/by-id-and-type` | 查詢資料 (`getMapByIdAndType`) | `Query: refId: String`<br>`Query: type: Global.HeadersMapType` | `HeadersMapTO` |
| GET | `/api/headers/map/by-ref-id` | 查詢資料 (`getMapByRefId`) | `Query: refId: String` | `List<HeadersMapTO>` |
| GET | `/api/headers/map/by-type` | 查詢資料 (`getMapByType`) | `Query: type: Global.HeadersMapType` | `List<HeadersMapTO>` |
| POST | `/api/headers/map/update` | 儲存或更新 (`updateMap`) | `Body: req: HeadersMapTO` | `void` |
| DELETE | `/api/headers/map/delete` | 刪除資料 (`deleteMap`) | `Query: refId: String`<br>`Query: type: Global.HeadersMapType` | `void` |
| GET | `/api/headers/map/in-use` | 檢查使用狀態 (`isInUseMap`) | `Query: headersId: String`<br>`Query: type: Global.HeadersMapType` | `boolean` |
| GET | `/api/headers/map/headers-in-use` | 檢查使用狀態 (`headersIsInUse`) | `Query: headersId: String` | `boolean` |

### HostCredentialController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/HostCredentialController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/host-credential/all` | 查詢清單 (`getAll`) | 無 | `List<HostCredentialTO>` |
| GET | `/api/host-credential` | 查詢資料 (`getByHost`) | `Query: host: String` | `HostCredentialTO` |
| POST | `/api/host-credential/update` | 儲存或更新 (`update`) | `Body: req: HostCredentialTO` | `void` |
| DELETE | `/api/host-credential/delete` | 刪除資料 (`delete`) | `Query: host: String` | `void` |
| POST | `/api/host-credential/test` | 試打網址，不儲存 (`test`) | `Body: req: HostCredentialTestReqTO` | `HostCredentialTestResultTO` |

### ConsoleLogController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/ConsoleLogController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/console-log/recent` | 取得記憶體中的主控台 log (`getRecent`) | `Query: afterSeq: Long`（選填） | `List<ConsoleLogTO>` |
| GET | `/api/console-log/stream` | 主控台 SSE 推播 (`stream`) | 無 | `SseEmitter` |

### NotificationController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/NotificationController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/notification/all` | 查詢清單 (`getAll`) | 無 | `List<NotificationTO>` |
| GET | `/api/notification/unread-count` | 未讀數 (`getUnreadCount`) | 無 | `long` |
| POST | `/api/notification/read` | 指定通知標為已讀 (`read`) | `Body: notificationIds: List<String>` | `void` |
| POST | `/api/notification/read-all` | 全部已讀 (`readAll`) | `Query: before: Instant`（選填，UTC，例如 `2026-12-12T01:30:00Z`） | `void` |
| GET | `/api/notification/stream` | SSE 推播 (`stream`) | 無 | `SseEmitter` |

### ReplaceValueMapController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/ReplaceValueMapController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/replace-value-map/name-list` | 查詢清單 (`getNameList`) | 無 | `List<ReplaceValueMapTO>` |
| GET | `/api/replace-value-map/exist` | 檢查是否存在 (`existMap`) | `Query: name: String` | `boolean` |
| GET | `/api/replace-value-map/get` | 查詢資料 (`getByName`) | `Query: name: String` | `ReplaceValueMapTO` |
| POST | `/api/replace-value-map/update` | 儲存或更新 (`update`) | `Body: to: ReplaceValueMapTO` | `void` |
| DELETE | `/api/replace-value-map/delete` | 刪除資料 (`deleteByName`) | `Query: name: String` | `void` |

### SettingController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/SettingController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/setting/all` | 查詢清單 (`getAll`) | 無 | `List<SettingTO>` |
| POST | `/api/setting/update` | 儲存或更新 (`update`) | `Body: req: SettingTO` | `void` |
| POST | `/api/setting/update/all` | 儲存或更新 (`update`) | `Body: req: List<SettingTO>` | `void` |
| GET | `/api/setting/get-by-name` | 查詢資料 (`getByName`) | `Query: name: String` | `SettingTO` |
| POST | `/api/setting/changeDatabase` | 切換資料庫 (`changeDatabase`)；有爬蟲任務進行中時 409 | `Body: req: SettingTO` | `void` |

### SysController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/common/SysController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/sys/is-alive` | 檢查本機資料庫連線 (`isAlive`) | 無 | `ResponseEntity<String>` |
| POST | `/api/sys/refresh-dynamic-datasource` | 重新整理資料 (`refreshDynamicDatasource`) | 無 | `ResponseEntity<String>` |

<a id="connection"></a>

## 連線設定

### ApiRequestConfigController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/connection/ApiRequestConfigController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/api-config/exist` | 檢查是否存在 (`isExist`) | `Query: apiId: String` | `boolean` |
| GET | `/api/api-config/all` | 查詢清單 (`getAll`) | 無 | `List<ApiRequestConfigTO>` |
| POST | `/api/api-config/all/id` | 查詢資料 (`getListById`) | `Body: apiIds: List<String>` | `List<ApiRequestConfigTO>` |
| GET | `/api/api-config/id` | 查詢資料 (`getById`) | `Query: apiId: String` | `ApiRequestConfigTO` |
| POST | `/api/api-config/update` | 儲存或更新 (`update`) | `Body: apiRequestConfigTO: ApiRequestConfigTO` | `void` |
| POST | `/api/api-config/singalCallApi` | singalCallApi (`singalCallApi`) | `Body: request: SingalCallApiReqTO` | `JsonNode` |
| POST | `/api/api-config/delete` | 刪除資料 (`delete`) | `Body: apiRequestConfigTO: ApiRequestConfigTO` | `void` |

### DatabaseConfigController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/connection/DatabaseConfigController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/database-config/all` | 查詢清單 (`getAll`) | 無 | `List<DatabaseConfigTO>` |
| POST | `/api/database-config/test-connection` | 測試設定 (`testConnection`) | `Body: to: ConnectionTestReqTO` | `ConnectionTestResultTO` |
| POST | `/api/database-config/save` | 儲存或更新 (`save`) | `Body: to: DatabaseConfigTO` | `void` |
| DELETE | `/api/database-config/delete` | 刪除資料 (`delete`) | `Query: configId: String` | `void` |
| GET | `/api/database-config/open-local-folder` | 開啟本機目錄 (`openLocalFolder`) | `Query: configId: String` | `boolean` |

<a id="dataset"></a>

## 資料集

### DatasetController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/dataset/DatasetController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/dataset/get` | 查詢資料 (`getDataset`) | `Query: name: String` | `DatasetTO` |
| GET | `/api/dataset/get-data` | 查詢資料 (`getDatasetDataByName`) | `Query: name: String` | `DatasetDataTO` |
| GET | `/api/dataset/exist` | 檢查是否存在 (`existDataset`) | `Query: name: String` | `boolean` |
| GET | `/api/dataset/all` | 查詢清單 (`getAllDataset`) | 無 | `List<DatasetTO>` |
| POST | `/api/dataset/update` | 儲存或更新 (`updateDataset`) | `Body: req: DatasetTO` | `void` |
| DELETE | `/api/dataset/delete` | 刪除資料 (`deleteDataset`) | `Query: name: String` | `void` |
| GET | `/api/dataset/refresh` | 送出刷新背景任務 (`refreshData`) | `Query: name: String`<br>`Query: force: boolean，預設 false` | `SpiderJobTO` |
| GET | `/api/dataset/group` | 查詢群組內的 Dataset (`getDatasetListByGroup`) | `Query: groupName: String` | `List<DatasetTO>` |
| GET | `/api/dataset/group/refresh` | 送出背景任務，刷新群組內所有 `all` 類型 Dataset；`force = true` 時重爬並重建所有 Dataset (`refreshDataByGroup`) | `Query: groupName: String`<br>`Query: force: boolean，預設 false` | `SpiderJobTO` |
| POST | `/api/dataset/name-list/refresh` | 每個 Dataset 各送出一個刷新背景任務 (`refreshDataByNameList`) | `Body: nameList: List<String>`<br>`Query: force: boolean，預設 false` | `List<SpiderJobTO>` |
| POST | `/api/dataset/name-list/get-data` | 查詢資料 (`getDatasetDataByNameList`) | `Body: nameList: List<String>` | `List<DatasetDataTO>` |
| POST | `/api/dataset/quick-refresh` | 快速更新 (`quickRefresh`) | `Body: to: DatasetQuickRefreshTO` | `Map<String,Object>` |

快速刷新將爬蟲回傳物件合併至既有群組資料：同名頂層欄位更新，未回傳欄位保留，
`{}` 不會清空舊資料。`byKey` 須符合群組設定，`primeKey` 不可為空；主鍵欄位固定使用
請求指定的 `primeKey`，爬蟲不能覆蓋。重新整理清單時，主鍵欄位也會從群組資料的
`primeValue` 補正，自訂欄位不能改變清單的主鍵。

快速刷新不會重跑整個 Dataset 刷新（不執行群組 API 刷新、歸檔、批次爬蟲，也不重建整份清單）。
它只對這一筆套用共用欄位、Dataset 欄位與過濾條件，再替換 `dataset_data` 中同主鍵的資料：
已存在則原位置替換，不存在則加在最後；若此主鍵不在 Dataset 來源內（檔案、資料夾、文字、
分頁的判斷規則與一般刷新相同），或被過濾條件排除，則從清單移除並回傳 `{}`。
file／folder 來源路徑不存在時不更新清單。開啟群組自動下載時，只下載這一筆的圖片。

`DatasetConfig.type = "pagination"` 的來源為 SpiderPagination：`spiderPaginationId` 指定
`spider_pagination_data` 的分頁設定，以 `dataId` 為主鍵；`spiderPaginationGroupIds`（`List<String>`）
只讀取這些 groupId，null 時讀取全部，不要送空 list。同一 dataId 出現在多個 groupId 時取 list 中排在前面的
groupId（null 時依 groupId 字串排序）。`urlKey`（普通 key 或 JSONPath）從該筆 `data` 讀取詳細頁 URL，
有值時以 URL 執行預設 Spider，空白或取不到時改以主鍵執行。
刷新時先以相同的 `force`（預設 `false`）執行這些 groupId 的分頁爬蟲，再讀取分頁資料；分頁爬蟲失敗時整個刷新失敗。
單筆刷新不執行分頁爬蟲。舊欄位 `scrapyPagination` 已移除，讀取時忽略。
詳見 [Group Dataset Spider](group-dataset-spider.md#分頁-dataset-來源)。

強制刷新（`force = true`）、爬取失敗的處理與重爬方式見 [強制刷新](group-dataset-spider.md#強制刷新與失敗處理)。

Dataset 過濾、群組共用欄位與群組刷新見 [群組管理 Dataset](group-dataset-filter.md)。

### GroupDatasetController

Spider 設定與既有資料升級方式見 [GroupDataset Spider 設定](group-dataset-spider.md)。

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/dataset/GroupDatasetController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/group-dataset/get` | 查詢資料 (`getGroupDataset`) | `Query: groupName: String` | `GroupDatasetTO` |
| GET | `/api/group-dataset/exist` | 檢查是否存在 (`existGroupDataset`) | `Query: groupName: String` | `boolean` |
| GET | `/api/group-dataset/all` | 查詢清單 (`getAllGroupDataset`) | 無 | `List<GroupDatasetTO>` |
| POST | `/api/group-dataset/update` | 儲存或更新 (`updateGroupDataset`) | `Body: req: GroupDatasetTO` | `void` |
| DELETE | `/api/group-dataset/delete` | 刪除資料 (`deleteGroupDataset`) | `Query: groupName: String` | `void` |
| GET | `/api/group-dataset/refresh` | 送出群組刷新背景任務（`force=false`：`refreshApiGroupDataset`；`force=true`：`syncApiGroupDataset`）。只對 API 群組有作用，其他類型任務結果為「不是 API 群組，資料由 dataset 刷新時補齊」 | `Query: groupName: String`<br>`Query: force: boolean，預設 false` | `SpiderJobTO` |

### GroupDatasetDataController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/dataset/GroupDatasetDataController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/group-dataset-data/get` | 查詢資料 (`getGroupDatasetData`) | `Query: groupName: String`<br>`Query: primeValue: String` | `GroupDatasetDataTO` |
| GET | `/api/group-dataset-data/exist` | 檢查是否存在 (`existGroupDatasetData`) | `Query: groupName: String`<br>`Query: primeValue: String` | `boolean` |
| GET | `/api/group-dataset-data/all` | 查詢清單 (`getAllGroupDatasetData`) | `Query: groupName: String` | `List<GroupDatasetDataTO>` |
| GET | `/api/group-dataset-data/all-only-prime-value` | 查詢清單 (`getAllGroupDatasetDataNoJson`) | `Query: groupName: String` | `List<GroupDatasetDataTO>` |
| POST | `/api/group-dataset-data/update` | 儲存或更新 (`updateGroupDatasetData`) | `Body: req: GroupDatasetDataTO` | `void` |
| DELETE | `/api/group-dataset-data/delete` | 刪除資料 (`deleteGroupDatasetData`) | `Query: groupName: String`<br>`Query: primeValue: String` | `void` |
| POST | `/api/group-dataset-data/delete-list` | 批次刪除，回傳實際刪除筆數 (`deleteGroupDatasetDataList`) | `Query: groupName: String`<br>`Body: primeValues: List<String>` | `int` |
| DELETE | `/api/group-dataset-data/delete-image` | 刪除資料 (`deleteGroupDatasetDataForImage`) | `Query: groupName: String`<br>`Query: primeValue: String` | `String` |
| POST | `/api/group-dataset-data/update-list` | 儲存或更新 (`updateGroupDatasetDataList`) | `Body: req: List<GroupDatasetDataTO>` | `void` |

<a id="file"></a>

## 檔案與磁碟

### DiskController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/file/DiskController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/disk/all` | 查詢清單 (`getAll`) | 無 | `List<DiskTO>` |
| POST | `/api/disk/add` | 新增資料 (`add`) | `Body: disk: String` | `void` |
| POST | `/api/disk/delete` | 刪除資料 (`delete`) | `Body: disk: String` | `void` |
| GET | `/api/disk/refresh` | 重新整理資料 (`refresh`) | 無 | `void` |

### FileController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/file/FileController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| POST | `/api/file/delete` | 刪除資料 (`delete`) | `Body: fileRequest: FileReqTO` | `boolean` |
| POST | `/api/file/move-to` | 移動檔案 (`moveTo`) | `Body: fileRequest: FileReqTO` | `boolean` |
| POST | `/api/file/file-exist` | 批次檢查檔案存在 (`fileExist`) | `Body: fileExistRequestList: List<FileExistReqTO>` | `Map<String, Boolean>` |
| POST | `/api/file/open-file` | 開啟本機目錄 (`openHGame`) | `Body: request: FileReqTO` | `boolean` |

### ImageProxyController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/file/ImageProxyController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/proxy-image` | 查詢資料 (`getImage`) | `Query: url: String` | `ResponseEntity<byte[]>` |

<a id="schedule"></a>

## 本機排程任務

行為與參數說明見 [本機排程任務](scheduled-task.md)。

### LocalScheduledTaskController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/schedule/LocalScheduledTaskController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/local-scheduled-task/all` | 查詢清單 (`getAll`) | 無 | `List<LocalScheduledTaskTO>` |
| GET | `/api/local-scheduled-task` | 查詢資料 (`getById`) | `Query: taskId: String` | `LocalScheduledTaskTO` |
| GET | `/api/local-scheduled-task/by-target` | 依目標查詢，供功能頁使用 (`getByTarget`) | `Query: taskType: Global.LocalScheduledTaskType`<br>`Query: targetId: String`（選填） | `List<LocalScheduledTaskTO>` |
| POST | `/api/local-scheduled-task/update` | 新增或更新並立即重新排程 (`update`) | `Body: req: LocalScheduledTaskTO` | `LocalScheduledTaskTO` |
| DELETE | `/api/local-scheduled-task/delete` | 刪除任務與執行紀錄 (`delete`) | `Query: taskId: String` | `void` |
| POST | `/api/local-scheduled-task/run` | 非同步立即執行一次 (`run`) | `Query: taskId: String` | `void` |
| GET | `/api/local-scheduled-task/logs` | 查詢最近執行紀錄 (`getLogs`) | `Query: taskId: String`<br>`Query: limit: Integer`（選填，預設 20，上限 100） | `List<LocalScheduledTaskLogTO>` |
| POST | `/api/local-scheduled-task/schedule/preview` | 驗證排程並預覽執行時間 (`previewSchedule`) | `Body: req: LocalSchedulePreviewReqTO` | `LocalSchedulePreviewTO` |

<a id="share"></a>

## 共用標籤

### ShareTagController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/share/ShareTagController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/share-tag/all` | 查詢清單 (`getAllTag`) | 無 | `List<ShareTagTO>` |
| POST | `/api/share-tag/add` | 新增資料 (`addTag`) | `Body: req: ShareTagTO` | `void` |
| DELETE | `/api/share-tag/delete` | 刪除資料 (`deleteTag`) | `Query: shareTagId: String` | `void` |
| GET | `/api/share-tag/in-use` | 查詢資料 (`getThemeHeaderIdsByShareTagId`) | `Query: shareTagId: String` | `List<String>` |
| POST | `/api/share-tag/value/by-ids` | 查詢資料 (`getShareTagValues`) | `Body: shareTagIds: List<String>` | `List<ShareTagValueTO>` |
| GET | `/api/share-tag/value/id` | 查詢資料 (`getShareTagValueById`) | `Query: shareTagId: String` | `List<ShareTagValueTO>` |
| POST | `/api/share-tag/value/add` | 新增資料 (`addShareTagValue`) | `Body: req: ShareTagValueTO` | `void` |
| DELETE | `/api/share-tag/value/delete` | 刪除資料 (`deleteShareTagValue`) | `Query: shareTagId: String`<br>`Query: value: String` | `void` |
| DELETE | `/api/share-tag/value/delete-list` | 刪除資料 (`deleteShareTagValueList`) | `Body: req: ShareTagValueDeleteListTO` | `void` |

<a id="spider"></a>

## Spider 爬蟲

### SpiderConfigController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderConfigController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/spider-config/all` | 查詢清單 (`getAllConfig`) | 無 | `List<SpiderConfigTO>` |
| GET | `/api/spider-config` | 查詢資料 (`getConfig`) | `Query: spiderId: String` | `SpiderConfigTO` |
| POST | `/api/spider-config/update` | 儲存或更新 (`updateConfig`) | `Body: req: SpiderConfigTO` | `void` |
| DELETE | `/api/spider-config/delete` | 刪除資料 (`deleteConfig`) | `Query: spiderId: String` | `void` |
| GET | `/api/spider-config/in-use` | 檢查使用狀態 (`isConfigInUse`) | `Query: spiderId: String` | `boolean` |

### SpiderController

單筆與批次明細爬蟲的步驟遇到無效 URL（含未替換的模板）、連線逾時、HTTP 請求或擷取錯誤時，僅記錄 log 並保留該筆目前已擷取的資料，繼續後續步驟與其他筆資料，不將此類錯誤拋至前端。每筆請求仍依原順序回傳一份結果；沒有取得任何欄位時回傳 `{}`，Dataset 批次更新仍會補上原始主鍵。設定不存在、請求設定不合法及執行緒中斷仍依原有錯誤處理。

`INITIAL_KEYS` pipeline 直接取得本次請求最初傳入的 `SpiderReqTO.primeKeyList` 陣列，不需要額外設定欄位：`{"type":"INITIAL_KEYS","enabled":true,"seq":1}`。所有爬蟲步驟（含空 URL）及 `EXTRACT_OBJECTS` 子欄位均可使用；未傳入 key 的 URL 執行與預覽會得到 `[]`。可接 `FIRST_VALUE` 取第一個 key，或接 `COMBINE_TO_STRING`，例如模板 `{{$[0]}}-{{$[1]}}`。此類型讀取初始參數，`CURRENT_DATA_KEY` 則讀取目前的擷取結果。擷取結果寫入時仍適用既有的字串清單正規化規則。

`CALCULATE` 的 `calculateConfig.expression` 支援 `#nowMillis()`（目前 Unix 毫秒時間戳記）與 `#nowSeconds()`（目前 Unix 秒時間戳記），皆無引數且不受時區影響，可直接參與運算，例如 `#nowMillis() + 60000`。不需要變數時可省略 `variablePaths` 或傳入 `[]`；pipeline 結果為整數字串。將擷取規則的 key 設為 `time` 後，後續 URL 可使用 `?time={{$.time}}`。每次呼叫會各自取得當下時間；需要共用同一時刻時，先儲存至欄位，再透過變數引用。

爬蟲步驟解析後的 URL 為 null、空字串或空白時，仍執行擷取規則與 pipeline：SELECT 使用空的 HTML 文件（`<html><head></head><body></body></html>`），JSON_PATH 使用 `{}`。此步驟不發送 HTTP 請求、不等待請求間隔，也不計入已發送請求；結果可供後續步驟的 URL 模板使用。JSON 路徑為空或不存在時，以 null 繼續執行 pipeline。既有的步驟跳過條件仍適用。

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| POST | `/api/spider/execute-pagination` | 執行爬取 (`executePagination`) | `Query: spiderPaginationId: String`<br>`Query: force: boolean，預設 false`<br>`Query: groupId: String，可省略` | `SpiderJobTO` |
| POST | `/api/spider/use-url` | 執行爬取 (`executeByUrl`) | `Body: req: SpiderReqTO` | `String` |
| POST | `/api/spider/use-prime-key` | 執行爬取 (`executeByPrimeKeyList`) | `Body: req: SpiderReqTO` | `String` |
| POST | `/api/spider/preview-extraction` | 預覽擷取結果 (`previewExtraction`) | `Body: req: SpiderItemTO` | `String` |
| POST | `/api/spider/preview-extraction-with-file` | 預覽擷取結果 (`previewExtractionWithFile`) | `Part: file: MultipartFile`<br>`Part: setting: SpiderItemTO` | `String` |

### SpiderJobController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderJobController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/spider-job/active` | 進行中的背景任務 (`getActive`) | 無 | `List<SpiderJobTO>` |
| GET | `/api/spider-job/latest` | 最近的背景任務 (`getLatest`) | `Query: limit: Integer`（選填，預設 50、最多 200） | `List<SpiderJobTO>` |
| POST | `/api/spider-job/fail` | 手動把卡住的任務標為失敗並釋放鎖 (`fail`)；不存在 404、已結束 400 | `Query: jobId: String` | `SpiderJobTO` |

### SpiderItemController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderItemController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/spider-item/all` | 查詢清單 (`getAllItem`) | 無 | `List<SpiderItemTO>` |
| GET | `/api/spider-item` | 查詢資料 (`getItem`) | `Query: spiderItemId: String` | `SpiderItemTO` |
| GET | `/api/spider-item/by-spider-id` | 查詢資料 (`getItemBySpiderId`) | `Query: spiderId: String` | `List<SpiderItemTO>` |
| POST | `/api/spider-item/update` | 儲存或更新 (`updateItem`) | `Body: req: SpiderItemTO` | `void` |
| DELETE | `/api/spider-item/delete` | 刪除資料 (`deleteItem`) | `Query: spiderItemId: String` | `void` |
| GET | `/api/spider-item/in-use` | 檢查使用狀態 (`isItemInUse`) | `Query: spiderItemId: String` | `boolean` |
| POST | `/api/spider-item/by-id-list` | 查詢資料 (`getItemByIdList`) | `Body: spiderItemIdList: List<String>` | `List<SpiderItemTO>` |

### SpiderMappingController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderMappingController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/spider-mapping/all` | 查詢清單 (`getAllMapping`) | 無 | `List<SpiderMappingTO>` |
| GET | `/api/spider-mapping/by-spider-id` | 查詢資料 (`getMappingBySpiderId`) | `Query: spiderId: String` | `List<SpiderMappingTO>` |
| GET | `/api/spider-mapping` | 查詢資料 (`getMapping`) | `Query: spiderId: String`<br>`Query: executionOrder: Integer` | `SpiderMappingTO` |
| POST | `/api/spider-mapping/update` | 儲存或更新 (`updateMapping`) | `Body: req: SpiderMappingTO` | `void` |
| POST | `/api/spider-mapping/update-list` | 儲存或更新 (`updateMappingList`) | `Body: req: List<SpiderMappingTO>` | `void` |
| DELETE | `/api/spider-mapping/delete` | 刪除資料 (`deleteMapping`) | `Query: spiderId: String`<br>`Query: executionOrder: Integer`<br>`Query: spiderItemId: String` | `void` |
| DELETE | `/api/spider-mapping/delete-by-spider-id` | 刪除資料 (`deleteMappingBySpiderId`) | `Query: spiderId: String` | `void` |
| GET | `/api/spider-mapping/in-use-by-spider-item-id` | 檢查使用狀態 (`inUseBySpiderItemId`) | `Query: spiderItemId: String` | `boolean` |

`/api/spider-mapping/delete` 僅在三個參數皆符合指定 mapping 時刪除，並將同一 `spiderId` 的剩餘項目依原執行順序從 0 連續編排 `executionOrder`。找不到指定 mapping 時不變更資料；刪除與重排在同一筆交易內完成。

### SpiderPaginationController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderPaginationController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/spider-pagination/all` | 查詢清單 (`getAll`) | 無 | `List<SpiderPaginationTO>` |
| GET | `/api/spider-pagination` | 查詢資料 (`getById`) | `Query: spiderPaginationId: String` | `SpiderPaginationTO` |
| POST | `/api/spider-pagination/update` | 儲存或更新 (`update`) | `Body: req: SpiderPaginationTO` | `void` |
| DELETE | `/api/spider-pagination/delete` | 刪除資料 (`delete`) | `Query: spiderPaginationId: String` | `void` |
| POST | `/api/spider-pagination/preview-params` | 預覽參數組合 (`previewParams`) | `Body: req: SpiderPaginationTO` | `List<SpiderPaginationParamPreviewTO>` |
| GET | `/api/spider-pagination/in-use` | 檢查使用狀態 (`inUse`) | `Query: spiderPaginationId: String` | `boolean` |

### SpiderPaginationDataController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/spider/SpiderPaginationDataController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/spider-pagination-data/all` | 查詢清單 (`getAll`) | 無 | `List<SpiderPaginationDataTO>` |
| GET | `/api/spider-pagination-data/by-spider-pagination-id` | 查詢資料 (`getBySpiderPaginationId`) | `Query: spiderPaginationId: String` | `List<SpiderPaginationDataTO>` |
| GET | `/api/spider-pagination-data/group-ids` | 查詢既有資料的所有 groupId，不重複且依字串排序 (`getGroupIds`) | `Query: spiderPaginationId: String` | `List<String>` |
| GET | `/api/spider-pagination-data` | 查詢資料 (`getById`) | `Query: spiderPaginationId: String`<br>`Query: groupId: String`<br>`Query: dataId: String` | `SpiderPaginationDataTO` |
| POST | `/api/spider-pagination-data/update` | 儲存或更新 (`update`) | `Body: req: SpiderPaginationDataTO` | `void` |
| DELETE | `/api/spider-pagination-data/delete` | 刪除資料 (`delete`) | `Query: spiderPaginationId: String`<br>`Query: groupId: String`<br>`Query: dataId: String` | `void` |
| DELETE | `/api/spider-pagination-data/delete-by-spider-pagination-id` | 刪除資料 (`deleteBySpiderPaginationId`) | `Query: spiderPaginationId: String` | `void` |
| GET | `/api/spider-pagination-data/in-use` | 檢查使用狀態 (`inUse`) | `Query: spiderPaginationId: String`<br>`Query: groupId: String`<br>`Query: dataId: String` | `boolean` |

<a id="theme"></a>

## 主題

### ThemeController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/theme/ThemeController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/theme/all` | 查詢清單 (`getAllTheme`) | 無 | `List<ThemeHeaderTO>` |
| GET | `/api/theme/id` | 查詢資料 (`getByHeaderId`) | `Query: headerId: String` | `ThemeHeaderTO` |
| POST | `/api/theme/one` | 查詢資料 (`findTheme`) | `Body: headerTO: ThemeHeaderTO` | `ThemeHeaderTO` |
| POST | `/api/theme/exist` | 檢查是否存在 (`existTheme`) | `Body: headerTO: ThemeHeaderTO` | `boolean` |
| POST | `/api/theme/update` | 儲存或更新 (`updateTheme`) | `Body: theme: ThemeHeaderTO` | `void` |
| POST | `/api/theme/delete` | 刪除資料 (`deleteTheme`) | `Body: headerTO: ThemeHeaderTO` | `void` |
| POST | `/api/theme/copy` | 複製資料 (`copyTheme`) | `Body: copyThemeRequest: CopyThemeReqTO` | `void` |
| POST | `/api/theme/custom/value` | 查詢資料 (`findCustomValue`) | `Body: request: ThemeCustomValueReqTO` | `Map<String, Map<String, String>>` |
| POST | `/api/theme/custom/update` | 儲存或更新 (`updateCustomValue`) | `Body: customValueTO: ThemeCustomValueTO` | `void` |
| GET | `/api/theme/top-custom/value` | 查詢資料 (`findTopCustomValue`) | `Query: headerId: String` | `Map<String, String>` |
| POST | `/api/theme/top-custom/update` | 儲存或更新 (`updateTopCustomValue`) | `Body: topCustomValueTO: ThemeTopCustomValueTO` | `void` |

### ThemeHiddenController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/theme/ThemeHiddenController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/theme-hidden/all` | 查詢清單 (`getAll`) | 無 | `List<ThemeHiddenTO>` |
| POST | `/api/theme-hidden/save` | 儲存或更新 (`save`) | `Body: req: ThemeHiddenTO` | `void` |
| DELETE | `/api/theme-hidden/delete` | 刪除資料 (`delete`) | `Query: headerId: String` | `void` |

### ThemeItemController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/theme/ThemeItemController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/theme/item` | 查詢資料 (`getThemeItemById`) | `Query: type: Global.ThemeItemType`<br>`Query: itemId: String` | `ThemeItemTO` |
| GET | `/api/theme/item/all` | 查詢清單 (`getAllThemeItem`) | `Query: type: Global.ThemeItemType` | `List<ThemeItemTO>` |
| GET | `/api/theme/item/by-type` | 查詢資料 (`getThemeItemByType`) | `Query: type: Global.ThemeItemType` | `List<ThemeItemTO>` |
| GET | `/api/theme/item/header-id` | 查詢資料 (`getItemsByHeaderId`) | `Query: headerId: String` | `List<ThemeItemTO>` |
| POST | `/api/theme/item/update` | 儲存或更新 (`updateThemeItem`) | `Body: req: ThemeItemTO` | `void` |
| POST | `/api/theme/item/copy` | 複製資料 (`copyThemeItem`) | `Body: req: CopyThemeItemReqTO` | `void` |
| DELETE | `/api/theme/item/delete` | 刪除資料 (`deleteThemeItem`) | `Query: type: Global.ThemeItemType`<br>`Query: itemId: String` | `void` |

### ThemeItemMapController

[Controller 原始碼](../src/main/java/com/lsb/listProjectBackend/controller/theme/ThemeItemMapController.java)

| 方法 | 路徑 | 用途／處理方法 | 輸入參數 | 回傳型別 |
| --- | --- | --- | --- | --- |
| GET | `/api/theme/item/map/by-type` | 查詢資料 (`getThemeItemMapByType`) | `Query: type: Global.ThemeItemType` | `List<ThemeItemMapTO>` |
| GET | `/api/theme/item/map/with-item` | 查詢該 type 所有 header 對應的 theme item，略過 item 不存在的對應 (`getThemeItemMapWithItemByType`) | `Query: type: Global.ThemeItemType` | `List<ThemeItemMapWithItemTO>` |
| POST | `/api/theme/item/map/update` | 儲存或更新 (`updateThemeItemMap`) | `Body: req: ThemeItemMapTO` | `void` |
| DELETE | `/api/theme/item/map/delete` | 刪除資料 (`deleteThemeItemMap`) | `Query: type: Global.ThemeItemType`<br>`Query: headerId: String` | `void` |
| GET | `/api/theme/item/map/in-use` | 檢查使用狀態 (`themeItemMapInUse`) | `Query: type: Global.ThemeItemType`<br>`Query: itemId: String` | `boolean` |

## 特殊端點與回應注意事項

- `POST /api/spider/execute-pagination` 的 `spiderPaginationId`、`force`、`groupId` 均放在 Query，`force` 預設為 `false`；`groupId` 省略時執行全部參數組。
- `execute-pagination`、`dataset/refresh`、`dataset/name-list/refresh`、`dataset/group/refresh`、`group-dataset/refresh` 送出背景任務後立即回傳 `SpiderJobTO`，不等待執行完成；與進行中任務的鎖衝突時回傳 409，目標不存在時回傳 404。`dataset/quick-refresh` 在其 Dataset 或群組被鎖住時回傳 409。詳見 [爬蟲背景任務](spider-job.md)。
- `POST /api/spider/preview-extraction-with-file` 使用 `multipart/form-data`，包含二進位 `file` 與 JSON `setting`（`SpiderItemTO`，此 part 使用 `application/json`）。
- `POST /api/api-config/singalCallApi` 保留現有拼字；本文為 `{"apiId":"example","json":{"id":"123"}}`。`json` 提供儲存設定的模板代入資料；詳見 [API request 設定](api-request-config.md)。
- `POST /api/api-config/delete` 仍以 JSON Body 傳入設定物件；並非 DELETE 或 Query 參數。
- `GET /api/dataset/refresh`、`GET /api/group-dataset/refresh`與 `GET /api/disk/refresh` 具有更新行為；請依實際用途呼叫。
- Dataset 刷新開啟歸檔（`config.filing`）且 `config.filingTrashEmptyFolder` 為 `true`（預設 `false`）時，歸檔完成後會把來源目錄第一層的空資料夾（不論名稱）移到垃圾桶；只含 `Thumbs.db`、`desktop.ini`、`.DS_Store` 也算空。不檢查更深層的資料夾；`\\` 開頭的網路路徑沒有垃圾桶，略過不處理；移動失敗只記錄警告，不影響刷新。
- `system_time_zone` 只接受 `Global.Timezones` 的名稱（例如 `ASIA_TAIPEI`），其他值經 `/api/setting/update`（`/update/all`）寫入時回傳 400 `SYSTEM_TIME_ZONE_INVALID`。值改變時，沒有設定時區的排程任務會重新排程。
- 有爬蟲背景任務進行中時，`POST /api/setting/changeDatabase`、改變 `current_dynamic_database` 值的 `/api/setting/update`（`/update/all`）與 `POST /api/sys/refresh-dynamic-datasource` 回傳 409。
- 檔案移動、開啟目錄與瀏覽器視窗操作發生在後端電腦。`/api/file/delete` 嘗試移至垃圾桶；非本地 UNC 路徑會被拒絕。
- `POST /api/local-scheduled-task/run` 不等待執行完成；任務不存在回傳 404，執行中回傳 409。排程設定、時區或任務參數不合法時，`update` 與 `schedule/preview` 回傳 400。手動執行對停用中的任務也有效。
- `GET /api/proxy-image` 成功回傳圖片位元組，Content-Type 為 `image/jpeg`，快取一天；失敗回傳 HTTP 400。
- `GET /api/sys/is-alive` 成功為 HTTP 200；資料庫不可用為 503。`POST /api/sys/refresh-dynamic-datasource` 失敗為 500。
- 錯誤回應：`LsbException` 由全域處理器回傳 RFC 9457 ProblemDetail（`application/problem+json`），欄位為 `type`、`title`、`status`、`detail`、`instance`，加上擴充欄位 `code`（`ErrorCode` 名稱）與 `args`（佔位符參數物件）。前端以 `code` 查翻譯檔並代入 `args`；缺翻譯時顯示 `detail`（後端預設訊息）。尚未分配專屬代碼的錯誤為 `GENERIC`，原文放在 `args.detail`。未被攔截的 `IllegalArgumentException` 回傳 400，`code` 為 `INVALID_ARGUMENT`，原文放在 `args.detail`。其他錯誤未在此宣告為固定格式。完整代碼清單見 [錯誤回應與錯誤代碼](error-code.md)。
- `POST /api/theme/copy`：來源主題不存在回傳 404（`THEME_NOT_FOUND`），目標主題已存在回傳 409（`THEME_ALREADY_EXISTS`）。
- 請求被網站的驗證頁擋下時回傳 HTTP 428，`code` 為 `CHALLENGE_REQUIRED`，`args` 為 `{host, url}`。所有爬蟲遇到時都立即停止並寫入通知；Dataset 刷新的多筆爬蟲不回傳 428，而是保存已完成的部分；分頁爬蟲在背景執行，改為任務 `FAILED`；詳見 [Host 憑證與驗證通知](host-credential.md)。
- `GET /api/notification/stream` 為 `text/event-stream`，新增或更新通知時送出名稱為 `notification` 的事件；爬蟲背景任務送出、開始、結束時送出名稱為 `spider-job` 的事件，內容為目前所有進行中任務的完整清單。
- 主控台 log：後端所有經過 logback 的輸出（與主控台相同，含 `org.hibernate.SQL`）保存在記憶體中，只保留最近 2000 行，重啟即清空，不寫入資料庫。`GET /api/console-log/recent` 回傳 `seq` 大於 `afterSeq` 的行（未帶則回傳全部），依 `seq` 遞增。之後新增的行約每 500ms 批次由主控台專用的 `GET /api/console-log/stream`（`text/event-stream`）送出名稱為 `console-log` 的事件，與 `/api/notification/stream` 分開；沒有連線時不推送。前端開頁時先呼叫 `recent`，重連後以最後收到的 `seq` 補抓。詳見 [網頁主控台](console-log.md)。

## 呼叫範例

```powershell
# 查詢設定是否存在
Invoke-RestMethod -Method Get -Uri 'http://localhost:8081/list-project-backend/api/api-config/exist?apiId=example'

# 依 ID 清單查詢，Body 為 JSON 陣列
Invoke-RestMethod -Method Post -Uri 'http://localhost:8081/list-project-backend/api/api-config/all/id' -ContentType 'application/json' -Body '["example","another"]'

# 分頁爬蟲，參數放在 Query
Invoke-RestMethod -Method Post -Uri 'http://localhost:8081/list-project-backend/api/spider/execute-pagination?spiderPaginationId=example&force=false'
```

## DTO 與列舉型別索引

下列連結提供請求／回應物件欄位與列舉定義。Java 型別不等同完整 JSON 契約；序列化註解與 Service 行為仍需一併參照。

- [ApiRequestConfigTO](../src/main/java/com/lsb/listProjectBackend/domain/connection/ApiRequestConfigTO.java)
- [ConnectionTestReqTO](../src/main/java/com/lsb/listProjectBackend/domain/connection/ConnectionTestReqTO.java)
- [ConnectionTestResultTO](../src/main/java/com/lsb/listProjectBackend/domain/connection/ConnectionTestResultTO.java)
- [CookieListMapTO](../src/main/java/com/lsb/listProjectBackend/domain/common/CookieListMapTO.java)
- [CookieListTO](../src/main/java/com/lsb/listProjectBackend/domain/common/CookieListTO.java)
- [CopyThemeItemReqTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/CopyThemeItemReqTO.java)
- [CopyThemeReqTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/CopyThemeReqTO.java)
- [DatabaseConfigTO](../src/main/java/com/lsb/listProjectBackend/domain/connection/DatabaseConfigTO.java)
- [DatasetDataTO](../src/main/java/com/lsb/listProjectBackend/domain/dataset/DatasetDataTO.java)
- [DatasetQuickRefreshTO](../src/main/java/com/lsb/listProjectBackend/domain/dataset/DatasetQuickRefreshTO.java)
- [DatasetTO](../src/main/java/com/lsb/listProjectBackend/domain/dataset/DatasetTO.java)
- [DiskTO](../src/main/java/com/lsb/listProjectBackend/domain/file/DiskTO.java)
- [FileExistReqTO](../src/main/java/com/lsb/listProjectBackend/domain/file/FileExistReqTO.java)
- [FileReqTO](../src/main/java/com/lsb/listProjectBackend/domain/file/FileReqTO.java)
- [GroupDatasetDataTO](../src/main/java/com/lsb/listProjectBackend/domain/dataset/GroupDatasetDataTO.java)
- [GroupDatasetTO](../src/main/java/com/lsb/listProjectBackend/domain/dataset/GroupDatasetTO.java)
- [HeadersMapTO](../src/main/java/com/lsb/listProjectBackend/domain/common/HeadersMapTO.java)
- [HeadersTO](../src/main/java/com/lsb/listProjectBackend/domain/common/HeadersTO.java)
- [HostCredentialTestReqTO](../src/main/java/com/lsb/listProjectBackend/domain/common/HostCredentialTestReqTO.java)
- [HostCredentialTestResultTO](../src/main/java/com/lsb/listProjectBackend/domain/common/HostCredentialTestResultTO.java)
- [HostCredentialTO](../src/main/java/com/lsb/listProjectBackend/domain/common/HostCredentialTO.java)
- [LocalScheduledTaskLogTO](../src/main/java/com/lsb/listProjectBackend/domain/schedule/LocalScheduledTaskLogTO.java)
- [LocalScheduledTaskTO](../src/main/java/com/lsb/listProjectBackend/domain/schedule/LocalScheduledTaskTO.java)
- [LocalSchedulePreviewReqTO](../src/main/java/com/lsb/listProjectBackend/domain/schedule/LocalSchedulePreviewReqTO.java)
- [LocalSchedulePreviewTO](../src/main/java/com/lsb/listProjectBackend/domain/schedule/LocalSchedulePreviewTO.java)
- [ConsoleLogTO](../src/main/java/com/lsb/listProjectBackend/domain/common/ConsoleLogTO.java)
- [NotificationTO](../src/main/java/com/lsb/listProjectBackend/domain/common/NotificationTO.java)
- [ReplaceValueMapTO](../src/main/java/com/lsb/listProjectBackend/domain/common/ReplaceValueMapTO.java)
- [SettingTO](../src/main/java/com/lsb/listProjectBackend/domain/common/SettingTO.java)
- [ShareTagTO](../src/main/java/com/lsb/listProjectBackend/domain/share/ShareTagTO.java)
- [ShareTagValueDeleteListTO](../src/main/java/com/lsb/listProjectBackend/domain/share/ShareTagValueDeleteListTO.java)
- [ShareTagValueTO](../src/main/java/com/lsb/listProjectBackend/domain/share/ShareTagValueTO.java)
- [SingalCallApiReqTO](../src/main/java/com/lsb/listProjectBackend/domain/connection/SingalCallApiReqTO.java)
- [SpiderConfigTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderConfigTO.java)
- [SpiderItemTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderItemTO.java)
- [SpiderJobTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderJobTO.java)
- [SpiderMappingTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderMappingTO.java)
- [SpiderPaginationDataTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderPaginationDataTO.java)
- [SpiderPaginationTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderPaginationTO.java)
- [SpiderReqTO](../src/main/java/com/lsb/listProjectBackend/domain/spider/SpiderReqTO.java)
- [ThemeCustomValueReqTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeCustomValueReqTO.java)
- [ThemeCustomValueTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeCustomValueTO.java)
- [ThemeHeaderTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeHeaderTO.java)
- [ThemeHiddenTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeHiddenTO.java)
- [ThemeItemMapTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeItemMapTO.java)
- [ThemeItemMapWithItemTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeItemMapWithItemTO.java)
- [ThemeItemTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeItemTO.java)
- [ThemeTopCustomValueTO](../src/main/java/com/lsb/listProjectBackend/domain/theme/ThemeTopCustomValueTO.java)
- [Global 列舉定義](../src/main/java/com/lsb/listProjectBackend/utils/Global.java)

## OpenAPI 與維護方式

服務啟動後，可透過 `/list-project-backend/swagger-ui.html` 查看互動文件，或取得 `/list-project-backend/v3/api-docs`、`/list-project-backend/v3/api-docs.yaml`。使用方式見 [OpenAPI 說明](openapi.md)。新增或修改 Controller 路由、參數及回傳型別時，請同步更新本文件；本清單以目前原始碼為準，未實際執行每個 API。
