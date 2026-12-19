package com.lsb.listProjectBackend.service.dataset;

import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.entity.dynamic.dataset.Dataset;
import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationData;
import com.lsb.listProjectBackend.repository.dynamic.spider.SpiderPaginationDataRepository;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.JsonUtils;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.*;

/** 讀取 Dataset 的來源：file / folder 的檔案、text 的清單、pagination 的分頁資料。 */
@UseDynamic
@Service
@RequiredArgsConstructor
public class DatasetSourceReader {
    private final SpiderPaginationDataRepository spiderPaginationDataRepository;

    public boolean sourceExists(DatasetConfig datasetConfig) {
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
    public Optional<Map<String, File>> quickRefreshSource(DatasetConfig datasetConfig, String primeKey) {
        return switch (datasetConfig.getType()) {
            case file, folder -> getAllFile(datasetConfig).stream()
                    .filter(file -> primeKey.equals(Utils.getFileNameWithoutExtension(file)))
                    .reduce((first, second) -> second)
                    .map(file -> Map.of(primeKey, file));
            case text -> Utils.textToList(datasetConfig.getSpiderText(), ",").stream()
                    .anyMatch(x -> primeKey.equals(x.getFirst())) ? Optional.of(Map.of()) : Optional.empty();
            case pagination -> toPaginationKeyUrlMap(datasetConfig, findPaginationRows(datasetConfig))
                    .containsKey(primeKey)
                    ? Optional.of(Map.of())
                    : Optional.empty();
            case all -> Optional.of(Map.of());
        };
    }

    /** 讀取 Dataset 來源；只處理檔案與記憶體中的資料，不存取資料庫。 */
    public DatasetSource readSource(DatasetConfig datasetConfig, List<SpiderPaginationData> paginationRows) {
        Map<String, SourceTarget> targetByKey = new LinkedHashMap<>();
        Map<String, File> fileByName = new LinkedHashMap<>();
        switch (datasetConfig.getType()) {
            case file, folder -> {
                for (File file : getAllFile(datasetConfig)) {
                    String key = Utils.getFileNameWithoutExtension(file);
                    fileByName.put(key, file);
                    targetByKey.put(key, new SourceTarget(List.of(key), null));
                }
            }
            case text -> {
                for (List<String> line : Utils.textToList(datasetConfig.getSpiderText(), ",")) {
                    targetByKey.put(line.getFirst(), new SourceTarget(line, null));
                }
            }
            case pagination -> {
                for (var entry : toPaginationKeyUrlMap(datasetConfig, paginationRows).entrySet()) {
                    String key = entry.getKey();
                    String url = entry.getValue();
                    // 有 URL 時為 [主鍵, URL]，否則只有 [主鍵]
                    List<String> primeKeyList = url == null ? List.of(key) : List.of(key, url);
                    targetByKey.put(key, new SourceTarget(primeKeyList, url));
                }
            }
            case all -> {
                // 資料完全來自群組，沒有自己的來源
            }
        }
        return new DatasetSource(targetByKey, fileByName);
    }

    /** 一次讀出這些 dataset 用到的所有分頁資料。 */
    public List<SpiderPaginationData> findPaginationRows(List<Dataset> datasets) {
        List<String> spiderPaginationIds = datasets.stream()
                .map(Dataset::getConfig)
                .filter(config -> config.getType() == Global.DatasetConfigType.pagination)
                .map(DatasetConfig::getSpiderPaginationId)
                .filter(Utils::isNotBlank)
                .distinct()
                .toList();
        return spiderPaginationIds.isEmpty() ? List.of()
                : spiderPaginationDataRepository.findAllBySpiderPaginationIdIn(spiderPaginationIds);
    }

    /** 查詢單一 Dataset 的分頁資料；本身不執行分頁爬蟲。 */
    public List<SpiderPaginationData> findPaginationRows(DatasetConfig datasetConfig) {
        String spiderPaginationId = datasetConfig.getSpiderPaginationId();
        if (Utils.isBlank(spiderPaginationId)) {
            return List.of();
        }
        List<String> groupIds = paginationGroupIds(datasetConfig);
        return groupIds.isEmpty()
                ? spiderPaginationDataRepository.findAllBySpiderPaginationId(spiderPaginationId)
                : spiderPaginationDataRepository.findAllBySpiderPaginationIdAndGroupIdIn(spiderPaginationId, groupIds);
    }

    /** 去除重複；未設定時為空清單，代表使用全部 groupId。 */
    private static List<String> paginationGroupIds(DatasetConfig datasetConfig) {
        return Optional.ofNullable(datasetConfig.getSpiderPaginationGroupIds())
                .orElse(List.<String>of()).stream()
                .distinct()
                .toList();
    }

    /**
     * 從分頁資料取出屬於此 Dataset 的部分，回傳 dataId → 詳細頁 URL（未設定 urlKey 或取不到時為 null）。
     * 只使用 spiderPaginationGroupIds 的資料，null 時使用全部 groupId。
     * 同一 dataId 出現在多個 groupId 時，取 list 中排在前面的 groupId；null 時依 groupId 字串排序。
     * 只處理記憶體中的資料，paginationRows 可包含其他分頁設定的資料。
     */
    private static Map<String, String> toPaginationKeyUrlMap(DatasetConfig datasetConfig,
            List<SpiderPaginationData> paginationRows) {
        List<String> groupIds = paginationGroupIds(datasetConfig);
        Comparator<SpiderPaginationData> groupOrder = groupIds.isEmpty()
                ? Comparator.comparing(SpiderPaginationData::getGroupId, Comparator.nullsLast(Comparator.naturalOrder()))
                : Comparator.comparingInt(row -> groupIds.indexOf(row.getGroupId()));
        List<SpiderPaginationData> rows = paginationRows.stream()
                .filter(row -> Objects.equals(row.getSpiderPaginationId(), datasetConfig.getSpiderPaginationId()))
                .filter(row -> groupIds.isEmpty() || groupIds.contains(row.getGroupId()))
                .sorted(groupOrder)
                .toList();
        String urlKey = datasetConfig.getUrlKey();
        Map<String, String> result = new LinkedHashMap<>();
        for (SpiderPaginationData row : rows) {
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

    private static List<File> getAllFile(DatasetConfig datasetConfig) {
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
}
