package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.dataset.*;
import com.lsb.listProjectBackend.entity.dynamic.dataset.Dataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetDataPK;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import com.lsb.listProjectBackend.service.spider.SpiderService;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.type.TypeReference;
import com.lsb.listProjectBackend.mapper.dataset.DatasetDataMapper;
import com.lsb.listProjectBackend.mapper.dataset.DatasetMapper;
import com.lsb.listProjectBackend.repository.dynamic.dataset.DatasetDataRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.DatasetRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetDataRepository;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetRepository;
import com.lsb.listProjectBackend.service.file.ImageService;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationData;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;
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
    private final DatasetSourceReader datasetSourceReader;
    private final DatasetFilingService datasetFilingService;
    private final DatasetSpiderCrawler datasetSpiderCrawler;
    private final DatasetRowBuilder datasetRowBuilder;
    private final DatasetDataRepository datasetDataRepository;
    private final ImageService imageService;

    private final DatasetMapper datasetMapper;
    private final DatasetDataMapper datasetDataMapper;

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

    @Override
    public String refreshData(String name, boolean force) throws Exception {
        var dataset = datasetRepository.findById(name).orElse(null);
        if (dataset == null) {
            return "資料集不存在，未刷新";
        }
        DatasetConfig datasetConfig = dataset.getConfig();
        String groupName = datasetConfig.getGroupName();
        Global.DatasetConfigType configDatasetType = datasetConfig.getType();
        groupDatasetService.refreshApiGroupDataset(groupName);
        // 群組設定與資料只讀一次，爬蟲、重建清單與下載圖片共用
        GroupDatasetConfig groupConfig = getGroupDatasetConfig(groupName);
        Map<String, GroupDatasetData> rowByKey = datasetSpiderCrawler.findGroupRowByKey(groupName);
        long startTime = System.currentTimeMillis();
        // 1. 執行歸檔
        datasetFilingService.doFiling(datasetConfig);
        long endTime = System.currentTimeMillis();
        log.info("doFiling time: {} ms", endTime - startTime);
        startTime = System.currentTimeMillis();
        // 2. 執行爬蟲
        // all 把當前group所擁有資料放入資料集
        CrawlResult crawlResult = new CrawlResult(CrawlSummary.EMPTY, rowByKey);
        switch (configDatasetType) {
            case all -> {
                List<GroupDatasetData> groupRows = List.copyOf(rowByKey.values());
                DatasetData datasetData = datasetRowBuilder.buildAllTypeDatasetData(dataset, groupConfig, groupRows);
                datasetDataRepository.save(datasetData);
            }
            case file, folder, text -> crawlResult = doSpider(dataset, groupConfig, rowByKey, force);
            case pagination -> {
                // 先更新分頁資料再讀取；失敗時直接拋出，整個刷新失敗，不用舊清單繼續爬
                if (Utils.isNotBlank(datasetConfig.getSpiderPaginationId())) {
                    spiderService.executePaginationGroups(datasetConfig.getSpiderPaginationId(), force,
                            datasetConfig.getSpiderPaginationGroupIds());
                }
                crawlResult = doSpider(dataset, groupConfig, rowByKey, force);
            }
        }

        endTime = System.currentTimeMillis();
        log.info("spider time: {} ms", endTime - startTime);
        startTime = System.currentTimeMillis();
        // 下載圖片
        List<GroupDatasetData> latestRows = List.copyOf(crawlResult.rowByKey().values());
        downloadImages(groupConfig, latestRows);
        endTime = System.currentTimeMillis();
        log.info("downloadImages time: {} ms", endTime - startTime);
        return "已刷新" + crawlResult.summary().toMessage();
    }

    @Override
    public List<String> refreshDataByGroup(String groupName) throws Exception {
        // 只處理 all 類型：資料完全來自群組，不需要另外爬取
        var targets = datasetRepository.findByGroupNameAndType(groupName, Global.DatasetConfigType.all.name());
        if (targets.isEmpty()) {
            return List.of();
        }
        groupDatasetService.refreshApiGroupDataset(groupName);
        var groupConfig = getGroupDatasetConfig(groupName);
        var groupRows = groupDatasetDataRepository.findByGroupName(groupName);
        var saveList = targets.stream()
                .map(dataset -> datasetRowBuilder.buildAllTypeDatasetData(dataset, groupConfig, groupRows))
                .toList();
        datasetDataRepository.saveAll(saveList);
        downloadImages(groupConfig, groupRows);
        return targets.stream().map(Dataset::getName).toList();
    }

    @Override
    public String forceRefreshDataByGroup(String groupName) throws Exception {
        List<Dataset> datasets = datasetRepository.findByGroupName(groupName);
        if (datasets.isEmpty()) {
            return "群組沒有資料集";
        }
        groupDatasetService.refreshApiGroupDataset(groupName);
        GroupDatasetConfig groupConfig = getGroupDatasetConfig(groupName);
        List<SpiderPaginationData> paginationRows = datasetSourceReader.findPaginationRows(datasets);

        // 來源路徑不存在的 dataset 不更新清單，與一般刷新相同
        Map<Dataset, DatasetSource> sourceByDataset = new LinkedHashMap<>();
        for (Dataset dataset : datasets) {
            DatasetConfig datasetConfig = dataset.getConfig();
            if (!datasetSourceReader.sourceExists(datasetConfig)) {
                log.warn("資料集 {} 的來源路徑不存在，略過", dataset.getName());
                continue;
            }
            datasetFilingService.doFiling(datasetConfig);
            sourceByDataset.put(dataset, datasetSourceReader.readSource(datasetConfig, paginationRows));
        }

        Map<String, GroupDatasetData> rowByKey = datasetSpiderCrawler.findGroupRowByKey(groupName);
        List<SourceTarget> targets = datasetSpiderCrawler.mergeTargets(sourceByDataset.values());
        CrawlResult crawlResult = datasetSpiderCrawler.crawlAndSave("群組資料集 " + groupName, groupName,
                groupConfig, targets, rowByKey);
        Map<String, GroupDatasetData> latestRowByKey = crawlResult.rowByKey();

        List<DatasetData> saveList = new ArrayList<>();
        for (var entry : sourceByDataset.entrySet()) {
            DatasetData datasetData = datasetRowBuilder.buildDatasetData(entry.getKey(), entry.getValue(),
                    groupConfig, latestRowByKey);
            saveList.add(datasetData);
        }
        datasetDataRepository.saveAll(saveList);
        downloadImages(groupConfig, List.copyOf(latestRowByKey.values()));
        return "已刷新 " + saveList.size() + " 個資料集" + crawlResult.summary().toMessage();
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
        if (!datasetSourceReader.sourceExists(datasetConfig)) {
            // 與一般刷新相同：來源路徑不存在時不更新清單
            return new HashMap<>();
        }
        Optional<Map<String, File>> source = datasetSourceReader.quickRefreshSource(datasetConfig, primeKey);
        Map<String, Object> refreshed = source
                .map(files -> datasetRowBuilder.buildDatasetRows(List.of(groupDatasetData), datasetConfig,
                        groupConfig, files))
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

    /**
     * 爬取來源中的主鍵並重建清單；force 為 false 時只爬群組尚未取得的主鍵。
     * rowByKey 為呼叫端已讀出的群組資料，不會被修改；爬取後的內容在回傳結果中。
     */
    private CrawlResult doSpider(Dataset dataset, GroupDatasetConfig groupConfig,
            Map<String, GroupDatasetData> rowByKey, boolean force) throws Exception {
        DatasetConfig datasetConfig = dataset.getConfig();
        if (!datasetSourceReader.sourceExists(datasetConfig)) {
            return new CrawlResult(CrawlSummary.EMPTY, rowByKey);
        }
        String groupName = datasetConfig.getGroupName();
        List<SpiderPaginationData> paginationRows = datasetConfig.getType() == Global.DatasetConfigType.pagination
                ? datasetSourceReader.findPaginationRows(datasetConfig)
                : List.of();
        DatasetSource source = datasetSourceReader.readSource(datasetConfig, paginationRows);
        List<SourceTarget> targets = source.targetByKey().values().stream()
                .filter(target -> force || !rowByKey.containsKey(target.key()))
                .toList();
        CrawlResult crawlResult = datasetSpiderCrawler.crawlAndSave("資料集 " + dataset.getName(), groupName,
                groupConfig, targets, rowByKey);
        DatasetData datasetData = datasetRowBuilder.buildDatasetData(dataset, source, groupConfig,
                crawlResult.rowByKey());
        datasetDataRepository.save(datasetData);
        return crawlResult;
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

}
