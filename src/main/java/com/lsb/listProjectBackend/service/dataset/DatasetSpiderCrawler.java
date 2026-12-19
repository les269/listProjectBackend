package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.SpiderBatchResultTO;
import com.lsb.listProjectBackend.domain.spider.SpiderReqTO;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetSpider;
import com.lsb.listProjectBackend.mapper.dataset.GroupDatasetDataMapper;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetDataRepository;
import com.lsb.listProjectBackend.service.spider.SpiderService;
import com.lsb.listProjectBackend.utils.Global;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

/** 以群組的預設 Spider 爬取 Dataset 來源的主鍵，並合併存回群組資料。 */
@Slf4j
@UseDynamic
@Service
@RequiredArgsConstructor
public class DatasetSpiderCrawler {
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private final SpiderService spiderService;
    private final GroupDatasetDataRepository groupDatasetDataRepository;
    private final GroupDatasetDataMapper groupDatasetDataMapper;

    /** 同一主鍵只爬一次；多個 dataset 都有時取第一個，但有 URL 的優先。 */
    public List<SourceTarget> mergeTargets(Collection<DatasetSource> sources) {
        Map<String, SourceTarget> targetByKey = new LinkedHashMap<>();
        for (DatasetSource source : sources) {
            for (SourceTarget target : source.targetByKey().values()) {
                SourceTarget current = targetByKey.get(target.key());
                if (current == null || (current.url() == null && target.url() != null)) {
                    targetByKey.put(target.key(), target);
                }
            }
        }
        return List.copyOf(targetByKey.values());
    }

    public Map<String, GroupDatasetData> findGroupRowByKey(String groupName) {
        Map<String, GroupDatasetData> rowByKey = new LinkedHashMap<>();
        for (GroupDatasetData row : groupDatasetDataRepository.findByGroupName(groupName)) {
            rowByKey.put(row.getPrimeValue(), row);
        }
        return rowByKey;
    }

    /**
     * 以群組的預設 Spider 爬取 targets，合併到群組資料後批次儲存，回傳儲存後的群組資料。
     * rowByKey 不會被修改，沒有需要爬取時原樣放入回傳結果。
     * 查無資料的主鍵：已有群組資料時保留原資料，否則照樣儲存，避免每次刷新都重爬。
     * 中途停止時先儲存已完成的部分，再拋出例外，呼叫端不重建 dataset_data。
     */
    public CrawlResult crawlAndSave(String description, String groupName, GroupDatasetConfig groupConfig,
            List<SourceTarget> targets, Map<String, GroupDatasetData> rowByKey) throws Exception {
        GroupDatasetSpider spider = groupConfig != null && groupConfig.getType() == Global.GroupDatasetConfigType.spider
                ? getDefaultSpider(groupConfig)
                : null;
        if (spider == null || targets.isEmpty()) {
            return new CrawlResult(CrawlSummary.EMPTY, rowByKey);
        }
        String spiderId = spider.getSpiderId();
        List<SpiderReqTO> requests = targets.stream()
                .map(target -> new SpiderReqTO(spiderId, target.url(), target.primeKeyList()))
                .toList();
        SpiderBatchResultTO batchResult = spiderService.executeBatch(spiderId, requests);

        // 爬取可能很久，期間同群組的其他 dataset 可能已寫入，合併前重新讀取
        Map<String, GroupDatasetData> latestRowByKey = findGroupRowByKey(groupName);
        List<GroupDatasetData> saveList = new ArrayList<>();
        List<String> noDataKeys = new ArrayList<>();
        List<String> results = batchResult.results();
        for (int resultIndex = 0; resultIndex < results.size(); resultIndex++) {
            SourceTarget target = targets.get(resultIndex);
            GroupDatasetData existing = latestRowByKey.get(target.key());
            if (batchResult.noDataIndexes().contains(resultIndex)) {
                noDataKeys.add(target.key());
                if (existing != null) {
                    continue;
                }
            }
            saveList.add(mergeSpiderResult(groupName, groupConfig.getByKey(), target, existing,
                    results.get(resultIndex)));
        }
        if (!saveList.isEmpty()) {
            groupDatasetDataRepository.saveAll(saveList);
            for (GroupDatasetData row : groupDatasetDataMapper.toCopyEntityList(saveList)) {
                latestRowByKey.put(row.getPrimeValue(), row);
            }
        }

        CrawlSummary crawlSummary = new CrawlSummary(results.size() - noDataKeys.size(), noDataKeys.size());
        boolean stopped = batchResult.stopReason() != null;
        // 停止時第一筆未完成的就是失敗的那一筆，之後的都未執行
        List<String> unfinishedKeys = targets.stream().skip(results.size()).map(SourceTarget::key).toList();
        List<String> failedKeys = unfinishedKeys.stream().limit(1).toList();
        List<String> skippedKeys = unfinishedKeys.stream().skip(1).toList();
        if (stopped || !noDataKeys.isEmpty()) {
            // 主鍵以 JSON 陣列輸出，可直接貼到 /api/group-dataset-data/delete-list 的 body
            log.warn("刷新{} 有未成功的主鍵，groupName={}，查無資料={}，失敗={}，未執行={}", description, groupName,
                    objectMapper.writeValueAsString(noDataKeys), objectMapper.writeValueAsString(failedKeys),
                    objectMapper.writeValueAsString(skippedKeys));
        }
        if (stopped) {
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("success", crawlSummary.successCount());
            args.put("noData", crawlSummary.noDataCount());
            args.put("failed", failedKeys.size());
            args.put("skipped", skippedKeys.size());
            args.put("reason", batchResult.stopReason());
            throw new LsbException(ErrorCode.DATASET_REFRESH_STOPPED, args);
        }
        return new CrawlResult(crawlSummary, latestRowByKey);
    }

    /** 將爬蟲結果合併到既有資料：同名欄位以新結果為準（包含空值），爬蟲沒有回傳的欄位保留。 */
    private GroupDatasetData mergeSpiderResult(String groupName, String byKey, SourceTarget target,
            GroupDatasetData existing, String spiderResult) {
        Map<String, Object> json = new LinkedHashMap<>();
        if (existing != null && existing.getJson() != null) {
            json.putAll(existing.getJson());
        }
        Map<String, Object> spiderJson = objectMapper.readValue(spiderResult,
                new TypeReference<Map<String, Object>>() {
                });
        json.putAll(spiderJson);
        json.put(byKey, target.key());
        GroupDatasetData row = existing == null ? new GroupDatasetData() : existing;
        row.setGroupName(groupName);
        row.setPrimeValue(target.key());
        row.setJson(json);
        return row;
    }

    private static GroupDatasetSpider getDefaultSpider(GroupDatasetConfig config) {
        if (config.getGroupDatasetSpiderList() == null) {
            return null;
        }
        return config.getGroupDatasetSpiderList().stream()
                .filter(GroupDatasetSpider::isDefault).findFirst().orElse(null);
    }
}
