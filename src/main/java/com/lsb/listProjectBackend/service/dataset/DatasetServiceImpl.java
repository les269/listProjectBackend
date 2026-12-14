package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.dataset.*;
import com.lsb.listProjectBackend.entity.dynamic.dataset.Dataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetField;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetDataPK;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetSpider;
import com.lsb.listProjectBackend.domain.spider.SpiderReqTO;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import com.lsb.listProjectBackend.service.spider.SpiderService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.type.TypeReference;
import com.lsb.listProjectBackend.mapper.dataset.DatasetDataMapper;
import com.lsb.listProjectBackend.mapper.dataset.DatasetMapper;
import com.lsb.listProjectBackend.mapper.dataset.GroupDatasetDataMapper;
import com.lsb.listProjectBackend.repository.dynamic.dataset.DatasetDataRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.DatasetRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetDataRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetRepository;
import com.lsb.listProjectBackend.service.file.ImageService;
import com.lsb.listProjectBackend.repository.dynamic.spider.SpiderPaginationDataRepository;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationData;
import com.lsb.listProjectBackend.utils.JsonUtils;
import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionCondition;
import com.lsb.listProjectBackend.utils.ConditionUtils;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import com.sun.jna.platform.FileUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@UseDynamic
@Service
@RequiredArgsConstructor
public class DatasetServiceImpl implements DatasetService {
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private final DatasetRepository datasetRepository;
    private final GroupDatasetDataRepository groupDatasetDataRepository;
    private final GroupDatasetRepository groupDatasetRepository;
    private final GroupDatasetService groupDatasetService;
    private final SpiderService spiderService;
    private final SpiderJobService spiderJobService;
    private final SpiderPaginationDataRepository spiderPaginationDataRepository;
    private final DatasetDataRepository datasetDataRepository;
    private final ImageService imageService;

    private final DatasetMapper datasetMapper;
    private final DatasetDataMapper datasetDataMapper;
    private final GroupDatasetDataMapper groupDatasetDataMapper;

    public List<DatasetTO> getAllDataset() {
        return datasetMapper.toDomainList(datasetRepository.findAll());
    }

    @Override
    public List<DatasetTO> getDatasetListByGroup(String groupName) {
        return datasetMapper.toDomainList(datasetRepository.findByGroupName(groupName));
    }

    @Override
    public List<String> getDatasetNameListByGroup(String groupName) {
        return datasetRepository.findNameListByGroupName(groupName);
    }

    public void updateDataset(DatasetTO req) {
        Dataset datasetData = datasetMapper.toEntity(req);
        datasetRepository.save(datasetData);
    }

    public void deleteDataset(String name) {
        datasetRepository.deleteById(name);
    }

    public DatasetTO getDataset(String name) {
        return datasetMapper.toDomain(datasetRepository.findById(name).orElse(null));
    }

    @Override
    public List<DatasetTO> getDatasetListByNameList(List<String> nameList) {
        return datasetMapper.toDomainList(datasetRepository.findAllById(nameList));
    }

    public DatasetDataTO getDatasetDataByName(String name) {
        return datasetDataMapper.toDomain(datasetDataRepository.findById(name).orElse(null));
    }

    public List<DatasetDataTO> getDatasetDataByNameList(List<String> nameList) {
        return datasetDataMapper.toDomainList(datasetDataRepository.findAllById(nameList));
    }

    public boolean existDataset(String name) {
        return datasetRepository.existsById(name);
    }

    public void refreshData(String name) throws Exception {
        var dataset = datasetRepository.findById(name).orElse(null);
        if (dataset == null) {
            return;
        }
        DatasetConfig datasetConfig = dataset.getConfig();
        String groupName = datasetConfig.getGroupName();
        Global.DatasetConfigType configDatasetType = datasetConfig.getType();
        groupDatasetService.refreshGroupDataset(groupName);
        long startTime = System.currentTimeMillis();
        // 1. 執行歸檔
        doFiling(datasetConfig);
        long endTime = System.currentTimeMillis();
        log.info("doFiling time: {} ms", endTime - startTime);
        startTime = System.currentTimeMillis();
        // 2. 執行爬蟲
        // all 把當前group所擁有資料放入資料集
        switch (configDatasetType) {
            case all -> {
                var groupConfig = getGroupDatasetConfig(groupName);
                var groupRows = groupDatasetDataRepository.findByGroupName(groupName);
                datasetDataRepository.save(buildAllTypeDatasetData(dataset, groupConfig, groupRows));
            }
            case file, folder, text -> doSpider(name, datasetConfig, configDatasetType);
            case pagination -> {
                // 先更新分頁資料再讀取；失敗時直接拋出，整個刷新失敗，不用舊清單繼續爬
                if (Utils.isNotBlank(datasetConfig.getSpiderPaginationId())) {
                    spiderService.executePaginationGroups(datasetConfig.getSpiderPaginationId(), false,
                            datasetConfig.getSpiderPaginationGroupIds());
                }
                doSpider(name, datasetConfig, configDatasetType);
            }
        }

        endTime = System.currentTimeMillis();
        log.info("spider time: {} ms", endTime - startTime);
        startTime = System.currentTimeMillis();
        // 下載圖片
        doDownloadImage(groupName);
        endTime = System.currentTimeMillis();
        log.info("doDownloadImage time: {} ms", endTime - startTime);
    }

    @Override
    public List<String> refreshDataByGroup(String groupName) throws Exception {
        // 只處理 all 類型：資料完全來自群組，不需要另外爬取
        var targets = datasetRepository.findByGroupNameAndType(groupName, Global.DatasetConfigType.all.name());
        if (targets.isEmpty()) {
            return List.of();
        }
        groupDatasetService.refreshGroupDataset(groupName);
        var groupConfig = getGroupDatasetConfig(groupName);
        var groupRows = groupDatasetDataRepository.findByGroupName(groupName);
        var saveList = targets.stream()
                .map(dataset -> buildAllTypeDatasetData(dataset, groupConfig, groupRows))
                .toList();
        datasetDataRepository.saveAll(saveList);
        doDownloadImage(groupName);
        return targets.stream().map(Dataset::getName).toList();
    }

    @Override
    public Map<String, Object> quickRefresh(DatasetQuickRefreshTO to) throws Exception {
        String primeKey = to.primeKey();
        String byKey = to.byKey();
        Dataset dataset = datasetRepository.findById(to.datasetName()).orElse(null);
        if (dataset == null) {
            return null;
        }
        // 1.爬蟲獲取資料
        if (Utils.isBlank(to.spiderId())) {
            throw new IllegalArgumentException("spiderId is required");
        }
        var groupName = dataset.getConfig().getGroupName();
        // 同步執行不佔鎖，但此 dataset 或其群組正在背景刷新時不可執行，避免互相覆蓋
        spiderJobService.checkNotLocked(List.of(Global.SPIDER_JOB_LOCK_DATASET + dataset.getName(),
                Global.SPIDER_JOB_LOCK_GROUP + groupName));
        var groupConfig = getGroupDatasetConfig(groupName);
        if (groupConfig == null || Utils.isBlank(groupConfig.getByKey())
                || !groupConfig.getByKey().equals(byKey) || Utils.isBlank(primeKey)) {
            throw new IllegalArgumentException("A valid primeKey and the group's byKey are required");
        }
        String response = Global.QuickRefreshType.url.equals(to.quickRefreshType())
                ? spiderService.executeByUrl(to.spiderId(), to.url())
                : spiderService.executeByPrimeKeyList(to.spiderId(), to.params());
        Map<String, Object> responseJson = objectMapper.readValue(response, new TypeReference<Map<String, Object>>() {
        });
        if (responseJson == null) {
            throw new IllegalArgumentException("Spider response must be a JSON object");
        }

        // 2.根據primeKey跟group name去更新 group_dataset_data
        GroupDatasetData groupDatasetData = groupDatasetDataRepository
                .findById(new GroupDatasetDataPK(groupName, primeKey)).orElseGet(GroupDatasetData::new);
        Map<String, Object> json = new LinkedHashMap<>();
        if (groupDatasetData.getJson() != null) {
            json.putAll(groupDatasetData.getJson());
        }
        json.putAll(responseJson);
        json.put(byKey, primeKey);
        groupDatasetData.setGroupName(groupName);
        groupDatasetData.setPrimeValue(primeKey);
        groupDatasetData.setJson(json);
        groupDatasetDataRepository.save(groupDatasetData);

        // 3.只重建這一筆 datasetData 並替換清單中的同主鍵資料，不重跑整個資料集刷新
        DatasetConfig datasetConfig = dataset.getConfig();
        if (!sourceExists(datasetConfig)) {
            // 與一般刷新相同：來源路徑不存在時不更新清單
            return new HashMap<>();
        }
        Optional<Map<String, File>> source = quickRefreshSource(datasetConfig, primeKey);
        Map<String, Object> refreshed = source
                .map(files -> buildDatasetRows(List.of(groupDatasetData), datasetConfig, groupConfig, files))
                .filter(rows -> !rows.isEmpty())
                .map(List::getFirst)
                .orElse(null);
        DatasetData datasetData = datasetDataRepository.findById(dataset.getName()).orElseGet(() -> {
            DatasetData created = new DatasetData();
            created.setDatasetName(dataset.getName());
            return created;
        });
        List<Map<String, Object>> data = new ArrayList<>(Optional.ofNullable(datasetData.getData()).orElse(List.of()));
        int index = indexOfPrimeKey(data, byKey, primeKey);
        if (refreshed != null || index >= 0) {
            if (refreshed == null) {
                // 不屬於此資料集或被過濾條件排除
                data.remove(index);
            } else if (index >= 0) {
                data.set(index, refreshed);
            } else {
                data.add(refreshed);
            }
            datasetData.setData(data);
            datasetDataRepository.save(datasetData);
        }

        // 4.只下載這一筆的圖片
        downloadImages(groupConfig, List.of(groupDatasetData));
        return refreshed == null ? new HashMap<>() : refreshed;
    }

    private int indexOfPrimeKey(List<Map<String, Object>> data, String byKey, String primeKey) {
        for (int i = 0; i < data.size(); i++) {
            Map<String, Object> row = data.get(i);
            if (row != null && primeKey.equals(Objects.toString(row.get(byKey), null))) {
                return i;
            }
        }
        return -1;
    }

    private boolean sourceExists(DatasetConfig datasetConfig) {
        String path = switch (datasetConfig.getType()) {
            case file -> datasetConfig.getFilePath();
            case folder -> datasetConfig.getFolderPath();
            case text, pagination, all -> null;
        };
        return path == null || (Utils.isNotBlank(path) && new File(path).exists());
    }

    /**
     * 判斷主鍵是否屬於此資料集的來源（規則同一般刷新）。
     * empty 表示不屬於；file / folder 類型會附帶該主鍵對應的檔案。
     */
    private Optional<Map<String, File>> quickRefreshSource(DatasetConfig datasetConfig, String primeKey) {
        return switch (datasetConfig.getType()) {
            case file, folder -> getAllFile(datasetConfig).stream()
                    .filter(file -> primeKey.equals(Utils.getFileNameWithoutExtension(file)))
                    .reduce((first, second) -> second)
                    .map(file -> Map.of(primeKey, file));
            case text -> Utils.textToList(datasetConfig.getSpiderText(), ",").stream()
                    .anyMatch(x -> primeKey.equals(x.getFirst())) ? Optional.of(Map.of()) : Optional.empty();
            case pagination -> getPaginationKeyUrlMap(datasetConfig).containsKey(primeKey)
                    ? Optional.of(Map.of())
                    : Optional.empty();
            case all -> Optional.of(Map.of());
        };
    }

    private void doFiling(DatasetConfig datasetConfig) {
        boolean filing = datasetConfig.isFiling();
        String filingRegular = datasetConfig.getFilingRegular();
        String pathString = switch (datasetConfig.getType()) {
            case Global.DatasetConfigType.file -> datasetConfig.getFilePath();
            case Global.DatasetConfigType.folder -> datasetConfig.getFolderPath();
            case text, pagination, all -> "";
        };
        if (!filing || Utils.isBlank(pathString, filingRegular)) {
            return;
        }
        File path = new File(pathString);
        if (!path.exists()) {
            return;
        }
        Pattern filingRegularPattern = Pattern.compile(datasetConfig.getFilingRegular());
        List<File> files = Arrays.stream(Objects.requireNonNull(
                path.listFiles(file -> shouldIncludeConfigFile(file, datasetConfig)))).toList();
        for (File file : files) {
            var fileName = file.getName();
            Matcher matcher = filingRegularPattern.matcher(fileName);
            if (matcher.find()) {
                new File(path + "\\" + matcher.group()).mkdir();
                file.renameTo(new File(path + "\\" + matcher.group() + "\\" + file.getName()));
            }
        }
        if (datasetConfig.isFilingTrashEmptyFolder()) {
            trashEmptyFilingFolders(path);
        }
    }

    /**
     * 將歸檔目錄第一層的空資料夾移到垃圾桶。網路路徑沒有垃圾桶（會直接刪除），因此略過；
     * 移動失敗只記錄警告，不影響刷新。
     */
    private void trashEmptyFilingFolders(File path) {
        if (path.getPath().startsWith("\\\\")) {
            return;
        }
        List<File> emptyFolders = Utils.findEmptySubfolders(path);
        if (emptyFolders.isEmpty()) {
            return;
        }
        try {
            FileUtils.getInstance().moveToTrash(emptyFolders.toArray(File[]::new));
            log.info("已將 {} 個空歸檔資料夾移到垃圾桶: {}", emptyFolders.size(), emptyFolders);
        } catch (IOException e) {
            log.warn("空歸檔資料夾移到垃圾桶失敗: {}", emptyFolders, e);
        }
    }

    private void doSpider(String datasetName, DatasetConfig datasetConfig, Global.DatasetConfigType type)
            throws Exception {
        // 群組名稱
        String groupName = datasetConfig.getGroupName();
        // 取得群組所有資料
        List<GroupDatasetData> allGroupDatasetDataList = groupDatasetDataRepository.findByGroupName(groupName);
        // 取得存在的 primeValue
        Set<String> primeValueSet = allGroupDatasetDataList.stream()
                .map(GroupDatasetData::getPrimeValue)
                .collect(Collectors.toSet());

        List<List<String>> targetList = new ArrayList<>();
        List<GroupDatasetData> groupDatasetDataList = new ArrayList<>();
        // file / folder 類型以檔名（不含副檔名）對應檔案，用於 path、fileName、fileSize 欄位
        Map<String, File> fileByName = Map.of();

        // 根據不同類型處理資料來源 (File 或 Text)
        if (type == Global.DatasetConfigType.file || type == Global.DatasetConfigType.folder) {
            if (type == Global.DatasetConfigType.file && !new File(datasetConfig.getFilePath()).exists()) {
                return;
            }
            if (type == Global.DatasetConfigType.folder && !new File(datasetConfig.getFolderPath()).exists()) {
                return;
            }
            // 取得所有檔案
            List<File> allFiles = getAllFile(datasetConfig);
            fileByName = allFiles.stream()
                    .collect(Collectors.toMap(Utils::getFileNameWithoutExtension, file -> file,
                            (first, second) -> second, LinkedHashMap::new));
            Set<String> allFileNameSet = fileByName.keySet();

            targetList = allFileNameSet.stream()
                    .filter(x -> !primeValueSet.contains(x))
                    .map(List::of)
                    .toList();

            groupDatasetDataList.addAll(allGroupDatasetDataList.stream()
                    .filter(x -> allFileNameSet.contains(x.getPrimeValue()))
                    .toList());
        } else if (type == Global.DatasetConfigType.text) {
            List<List<String>> textList = Utils.textToList(datasetConfig.getSpiderText(), ",");
            Set<String> firstTextSet = textList.stream().map(List::getFirst).collect(Collectors.toSet());

            targetList = textList.stream()
                    .filter(x -> !primeValueSet.contains(x.getFirst()))
                    .toList();

            groupDatasetDataList.addAll(allGroupDatasetDataList.stream()
                    .filter(x -> firstTextSet.contains(x.getPrimeValue()))
                    .toList());
        } else if (type == Global.DatasetConfigType.pagination) {
            Map<String, String> keyUrlMap = getPaginationKeyUrlMap(datasetConfig);
            Set<String> keys = keyUrlMap.keySet();
            // 過濾未獲取過的資料；有 URL 時為 [主鍵, URL]，否則只有 [主鍵]
            targetList = keyUrlMap.entrySet().stream()
                    .filter(x -> !primeValueSet.contains(x.getKey()))
                    .map(x -> x.getValue() == null ? List.of(x.getKey()) : List.of(x.getKey(), x.getValue()))
                    .toList();
            // 過濾已經取得的資料
            groupDatasetDataList.addAll(allGroupDatasetDataList.stream()
                    .filter(x -> keys.contains(x.getPrimeValue()))
                    .toList());
        }
        // 使用群組設定中的預設 Spider。
        var groupDatasetOptional = groupDatasetRepository.findById(groupName);
        GroupDatasetConfig config = groupDatasetOptional.map(GroupDataset::getConfig).orElse(null);
        GroupDatasetSpider spider = config != null && config.getType() == Global.GroupDatasetConfigType.spider
                ? getDefaultSpider(config)
                : null;
        if (spider != null && !targetList.isEmpty()) {
            GroupDatasetConfig groupDatasetConfig = groupDatasetOptional.get().getConfig();
            List<GroupDatasetData> saveGroupDataset = new ArrayList<>();

            String spiderId = spider.getSpiderId();
            var requests = targetList.stream()
                    .map(target -> new SpiderReqTO(spiderId, paginationUrl(type, target), target))
                    .toList();
            List<String> spiderResults = spiderService.executeBatch(spiderId, requests);

            // 被驗證頁中斷時結果筆數較少，只保存已完成的部分
            for (int resultIndex = 0; resultIndex < spiderResults.size(); resultIndex++) {
                List<String> target = targetList.get(resultIndex);
                log.info("spider key is {}", target.getFirst());
                Map<String, Object> spiderResult = objectMapper.readValue(spiderResults.get(resultIndex),
                        new TypeReference<Map<String, Object>>() {
                        });

                spiderResult.put(groupDatasetConfig.getByKey(), target.getFirst());
                String itemUrl = paginationUrl(type, target);
                if (itemUrl != null) {
                    spiderResult.put("__item_url", itemUrl);
                }
                GroupDatasetData groupDatasetData = new GroupDatasetData();
                groupDatasetData.setGroupName(groupName);
                groupDatasetData.setPrimeValue(target.getFirst());
                groupDatasetData.setJson(spiderResult);
                saveGroupDataset.add(groupDatasetData);
            }
            groupDatasetDataRepository.saveAll(saveGroupDataset);
            groupDatasetDataList.addAll(groupDatasetDataMapper.toCopyEntityList(saveGroupDataset));
            if (spiderResults.size() < targetList.size()) {
                // 未全部完成時不重建 dataset_data，下次刷新只會爬尚未取得的目標
                log.warn("Spider stopped early for dataset {}: {} of {} targets saved", datasetName,
                        spiderResults.size(), targetList.size());
                return;
            }
        }

        // 過濾並套用自訂欄位後保存至 DatasetData
        DatasetData datasetData = new DatasetData();
        datasetData.setDatasetName(datasetName);
        datasetData.setData(buildDatasetRows(groupDatasetDataList, datasetConfig, config, fileByName));
        datasetDataRepository.save(datasetData);
    }

    /** pagination 目標為 [主鍵, URL] 時回傳 URL；其他情況回傳 null（改以主鍵執行）。 */
    private static String paginationUrl(Global.DatasetConfigType type, List<String> target) {
        return type == Global.DatasetConfigType.pagination && target.size() > 1 ? target.getLast() : null;
    }

    /**
     * 讀取 SpiderPagination 已儲存的資料，回傳 dataId → 詳細頁 URL（未設定 urlKey 或取不到時為 null）。
     * 只讀取 spiderPaginationGroupIds 的資料，null 時讀取全部 groupId。
     * 同一 dataId 出現在多個 groupId 時，取 list 中排在前面的 groupId；null 時依 groupId 字串排序。
     * 只查詢一次資料庫，之後皆為記憶體處理；本身不執行分頁爬蟲。
     */
    private Map<String, String> getPaginationKeyUrlMap(DatasetConfig datasetConfig) {
        String spiderPaginationId = datasetConfig.getSpiderPaginationId();
        if (Utils.isBlank(spiderPaginationId)) {
            return Map.of();
        }
        List<String> groupIds = Optional.ofNullable(datasetConfig.getSpiderPaginationGroupIds())
                .orElse(List.<String>of()).stream()
                .distinct()
                .toList();
        List<SpiderPaginationData> rows;
        Comparator<SpiderPaginationData> groupOrder;
        if (groupIds.isEmpty()) {
            rows = spiderPaginationDataRepository.findAllBySpiderPaginationId(spiderPaginationId);
            groupOrder = Comparator.comparing(SpiderPaginationData::getGroupId,
                    Comparator.nullsLast(Comparator.naturalOrder()));
        } else {
            rows = spiderPaginationDataRepository.findAllBySpiderPaginationIdAndGroupIdIn(spiderPaginationId,
                    groupIds);
            groupOrder = Comparator.comparingInt(row -> groupIds.indexOf(row.getGroupId()));
        }
        String urlKey = datasetConfig.getUrlKey();
        Map<String, String> result = new LinkedHashMap<>();
        for (SpiderPaginationData row : rows.stream().sorted(groupOrder).toList()) {
            if (Utils.isBlank(row.getDataId()) || result.containsKey(row.getDataId())) {
                continue;
            }
            result.put(row.getDataId(), readPaginationUrl(row.getData(), urlKey));
        }
        return result;
    }

    private static String readPaginationUrl(Map<String, Object> data, String urlKey) {
        if (Utils.isBlank(urlKey) || data == null) {
            return null;
        }
        Object value = JsonUtils.getValueOrNull(JsonPath.parse(data), urlKey);
        if (value instanceof List<?> list) {
            value = list.size() == 1 ? list.getFirst() : null;
        }
        String url = value == null ? null : value.toString();
        return Utils.isBlank(url) ? null : url;
    }

    private DatasetData buildAllTypeDatasetData(Dataset dataset, GroupDatasetConfig groupConfig,
            List<GroupDatasetData> groupRows) {
        DatasetData datasetData = new DatasetData();
        datasetData.setDatasetName(dataset.getName());
        datasetData.setData(buildDatasetRows(groupRows, dataset.getConfig(), groupConfig, Map.of()));
        return datasetData;
    }

    /**
     * 將群組資料整理成 Dataset 資料列：複製 json 並補上主鍵、套用過濾條件、
     * 依序套用共用欄位與 Dataset 欄位，最後再補正主鍵（自訂欄位不能改變主鍵）。
     * 只處理記憶體中的資料，不存取資料庫；不修改群組資料本身。
     */
    private List<Map<String, Object>> buildDatasetRows(List<GroupDatasetData> groupRows,
            DatasetConfig datasetConfig, GroupDatasetConfig groupConfig, Map<String, File> fileByName) {
        String byKey = groupConfig != null && Utils.isNotBlank(groupConfig.getByKey())
                ? groupConfig.getByKey()
                : null;
        List<DatasetField> fields = mergeFieldList(groupConfig, datasetConfig);
        List<ExtractionCondition> filters = Optional.ofNullable(datasetConfig.getExtractionConditions())
                .orElse(List.of()).stream()
                .filter(x -> x != null && x.getConditionType() != null)
                .toList();
        boolean fileType = datasetConfig.getType() == Global.DatasetConfigType.file
                || datasetConfig.getType() == Global.DatasetConfigType.folder;
        List<Map<String, Object>> result = new ArrayList<>();
        for (GroupDatasetData row : groupRows) {
            Map<String, Object> json = datasetRowJson(row, groupConfig);
            if (!matchesFilter(json, filters)) {
                continue;
            }
            File file = fileType ? fileByName.get(row.getPrimeValue()) : null;
            for (DatasetField field : fields) {
                json.put(field.getKey(), fieldValue(field, json, file));
            }
            if (byKey != null) {
                json.put(byKey, row.getPrimeValue());
            }
            result.add(json);
        }
        return result;
    }

    private Map<String, Object> datasetRowJson(GroupDatasetData row, GroupDatasetConfig config) {
        Map<String, Object> json = new LinkedHashMap<>();
        if (row.getJson() != null) {
            json.putAll(row.getJson());
        }
        if (config != null && Utils.isNotBlank(config.getByKey())) {
            json.put(config.getByKey(), row.getPrimeValue());
        }
        return json;
    }

    /** 共用欄位在前、Dataset 欄位在後；同 key 時以 Dataset 欄位為準。 */
    private List<DatasetField> mergeFieldList(GroupDatasetConfig groupConfig, DatasetConfig datasetConfig) {
        List<DatasetField> own = Optional.ofNullable(datasetConfig.getFieldList()).orElse(List.of()).stream()
                .filter(x -> x != null && x.getType() != null)
                .toList();
        Set<String> ownKeys = own.stream().map(DatasetField::getKey).collect(Collectors.toSet());
        List<DatasetField> merged = new ArrayList<>();
        if (groupConfig != null && groupConfig.getCommonFieldList() != null) {
            groupConfig.getCommonFieldList().stream()
                    .filter(x -> x != null && x.getType() != null && !ownKeys.contains(x.getKey()))
                    .forEach(merged::add);
        }
        merged.addAll(own);
        return merged;
    }

    private boolean matchesFilter(Map<String, Object> json, List<ExtractionCondition> filters) {
        if (filters.isEmpty()) {
            return true;
        }
        var context = JsonPath.parse(json);
        return filters.stream().allMatch(x -> ConditionUtils.matches(x, context));
    }

    private String fieldValue(DatasetField field, Map<String, Object> json, File file) {
        String value = switch (field.getType()) {
            case fileName -> file == null ? "" : file.getName();
            case fileSize -> file == null ? "" : file.length() + "";
            case path -> file == null ? "" : file.getAbsolutePath();
            case fixedString -> Utils.replaceValue(Objects.toString(field.getFixedString(), ""), json);
        };
        if (field.isUseRegular() && Utils.isNotBlank(field.getReplaceRegular())) {
            value = value.replaceAll(field.getReplaceRegular(), Objects.toString(field.getReplaceRegularTo(), ""));
        }
        return value;
    }

    private void doDownloadImage(String groupName) {
        log.info("doDownloadImage start");
        var groupDataset = getGroupDatasetConfig(groupName);
        if (groupDataset != null && groupDataset.isAutoImageDownload()) {
            downloadImages(groupDataset, groupDatasetDataRepository.findByGroupName(groupName));
        }
        log.info("doDownloadImage end");
    }

    /** 下載尚未存在的圖片；只處理記憶體中的資料，不存取資料庫。 */
    private void downloadImages(GroupDatasetConfig groupDataset, List<GroupDatasetData> groupDatasetDataList) {
        if (groupDataset != null && groupDataset.isAutoImageDownload()) {
            var path = groupDataset.getImageSaveFolder();
            Set<String> nameList = Arrays.stream(Objects.requireNonNull(new File(path).list()))
                    .parallel()
                    .map(x -> Utils.windowsFileNameReplace(x).toLowerCase())
                    .collect(Collectors.toSet());
            groupDatasetDataList = groupDatasetDataList.stream()
                    .filter(x -> !nameList.contains(Utils.windowsFileNameReplace(x.getPrimeValue()).toLowerCase()))
                    .filter(x -> Utils.isNotBlank((String) x.getJson().get(groupDataset.getImageByKey())))
                    .toList();
            for (GroupDatasetData groupDatasetData : groupDatasetDataList) {
                String imageUrl = (String) groupDatasetData.getJson().get(groupDataset.getImageByKey());
                String fileName = groupDatasetData.getPrimeValue();
                String referer = (String) groupDatasetData.getJson().get("__image_referer");
                imageService.downloadImageFromUrl(imageUrl, path, Utils.windowsFileNameReplace(fileName),
                        new HashMap<>(), null, referer);
            }
        }
    }

    private GroupDatasetConfig getGroupDatasetConfig(String groupName) {
        var groupDatasetOptional = groupDatasetRepository.findById(groupName);
        if (groupDatasetOptional.isPresent()) {
            GroupDataset groupDataset = groupDatasetOptional.get();
            return groupDataset.getConfig();
        }
        return null;
    }

    private GroupDatasetSpider getDefaultSpider(GroupDatasetConfig config) {
        if (config.getGroupDatasetSpiderList() == null) {
            return null;
        }
        return config.getGroupDatasetSpiderList().stream()
                .filter(GroupDatasetSpider::isDefault).findFirst().orElse(null);
    }

    private List<File> getAllFile(DatasetConfig datasetConfig) {
        if (datasetConfig.getType() == Global.DatasetConfigType.file) {
            var path = new File(datasetConfig.getFilePath());
            // 取得目錄底下所有檔案
            var allFile = new ArrayList<>(Arrays.stream(Objects.requireNonNull(path.listFiles(File::isFile)))
                    .filter(file -> Utils.isBlank(datasetConfig.getFileExtension())
                            || Utils.checkFileExtension(file, datasetConfig.getFileExtension()))
                    .toList());
            // 有歸檔時需要檢索資料夾裡面的資料
            if (datasetConfig.isFiling()) {
                // 取得目錄底下的所有資料夾
                var folders = Arrays.stream(Objects.requireNonNull(path.listFiles(File::isDirectory))).toList();
                for (var folder : folders) {
                    // file是檔案,有限制副檔名時需要檢查副檔名是否相同
                    var subFiles = folder
                            .listFiles(file -> file.isFile() && (Utils.isBlank(datasetConfig.getFileExtension())
                                    || Utils.checkFileExtension(file, datasetConfig.getFileExtension())));
                    if (subFiles == null) {
                        continue;
                    }
                    allFile.addAll(List.of(subFiles));
                }
            }
            return allFile;
        } else if (datasetConfig.getType() == Global.DatasetConfigType.folder) {
            var path = new File(datasetConfig.getFolderPath());
            var folders = Arrays.stream(Objects.requireNonNull(path.listFiles(File::isDirectory))).toList();
            if (datasetConfig.isFiling()) {
                List<File> allFile = new ArrayList<>();
                for (var folder : folders) {
                    allFile.addAll(List.of(Objects.requireNonNull(folder.listFiles(File::isDirectory))));
                }
                return allFile;
            } else {
                return folders;
            }
        }
        return new ArrayList<>();
    }

    private boolean shouldIncludeConfigFile(File file, DatasetConfig config) {
        return switch (config.getType()) {
            case file -> {
                if (file.isFile()) {
                    if (Utils.isNotBlank(config.getFileExtension())) {
                        yield Utils.checkFileExtension(file, config.getFileExtension());
                    }
                    yield true;
                }
                yield false;
            }
            case folder -> file.isDirectory();
            default -> false;
        };
    }

}
