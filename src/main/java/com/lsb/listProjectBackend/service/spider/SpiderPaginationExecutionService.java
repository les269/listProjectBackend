package com.lsb.listProjectBackend.service.spider;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.ChallengeRequiredException;
import com.lsb.listProjectBackend.domain.spider.ExecutionContext;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationDataPK;
import com.lsb.listProjectBackend.service.common.CookieListService;
import com.lsb.listProjectBackend.service.common.HeadersService;
import com.lsb.listProjectBackend.service.common.HostCredentialService;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.JsonUtils;
import com.lsb.listProjectBackend.utils.Utils;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@UseDynamic
@Service
@RequiredArgsConstructor
public class SpiderPaginationExecutionService {
    private final SpiderPaginationService paginationService;
    private final SpiderPaginationDataService dataService;
    private final SpiderPaginationParameterService parameterService;
    private final SpiderExecutionService executionService;
    private final HeadersService headersService;
    private final CookieListService cookieListService;
    private final SpiderPaginationUpdatePolicy updatePolicy;
    private final HostCredentialService hostCredentialService;
    private final NotificationService notificationService;
    private final SettingService settingService;

    public List<SpiderPaginationDataTO> execute(String spiderPaginationId) throws Exception {
        return execute(spiderPaginationId, false);
    }

    public List<SpiderPaginationDataTO> execute(String spiderPaginationId, boolean force) throws Exception {
        return execute(spiderPaginationId, force, null);
    }

    /**
     * 執行入口：準備設定、展開參數，再依序執行各組分頁。
     *
     * @param targetGroupId 空白時執行全部參數組；否則只執行產生此 groupId 的參數組，
     *                      目前參數組合已產生不出此 groupId（參數設定已變更）時拋出錯誤
     */
    public List<SpiderPaginationDataTO> execute(String spiderPaginationId, boolean force, String targetGroupId)
            throws Exception {
        ExecutionContext context = createExecutionContext(spiderPaginationId, force);
        List<Map<String, Object>> combinations = parameterService.expand(
                context.getConfig().getParamSettings(), LocalDateTime.now(context.getSystemZone()));
        List<SpiderPaginationDataTO> records;
        if (Utils.isBlank(targetGroupId)) {
            records = dataService.getBySpiderPaginationId(spiderPaginationId);
        } else {
            String template = context.getConfig().getGroupIdTemplate();
            combinations = combinations.stream()
                    .filter(params -> targetGroupId.equals(JsonUtils.replaceValueByJsonPath(template, params)))
                    .toList();
            if (combinations.isEmpty()) {
                throw new LsbException(ErrorCode.SPIDER_PAGINATION_GROUP_NOT_GENERATED, "groupId", targetGroupId);
            }
            records = dataService.getBySpiderPaginationIdAndGroupId(spiderPaginationId, targetGroupId);
        }
        return executeCombinations(context, combinations, records);
    }

    /**
     * 只執行產生指定 groupId 的參數組，供 Dataset 刷新使用。
     * 與單一 groupId 的執行不同，目前參數組合產生不出的 groupId 直接略過，不拋出錯誤；
     * 全部都產生不出時不發出任何請求，回傳空清單。
     *
     * @param targetGroupIds 要執行的 groupId 清單；空清單時執行全部參數組
     */
    public List<SpiderPaginationDataTO> executeGroups(String spiderPaginationId, boolean force,
            List<String> targetGroupIds) throws Exception {
        if (Utils.isEmpty(targetGroupIds)) {
            return execute(spiderPaginationId, force);
        }
        ExecutionContext context = createExecutionContext(spiderPaginationId, force);
        String groupIdTemplate = context.getConfig().getGroupIdTemplate();
        Set<String> targets = new HashSet<>(targetGroupIds);
        // 展開全部參數組合，用 groupIdTemplate 算出每組的 groupId，只留下指定的 groupId；
        // 例如參數 year = [2025, 2026]、template = "anime-{{$.year}}"、指定 ["anime-2026"]
        // 跟targetGroupIds比對保留當前參數組有的參數
        List<Map<String, Object>> combinations = parameterService.expand(
                context.getConfig().getParamSettings(), LocalDateTime.now(context.getSystemZone()))
                .stream()
                .filter(params -> targets.contains(JsonUtils.replaceValueByJsonPath(groupIdTemplate, params)))
                .toList();
        if (combinations.isEmpty()) {
            return List.of();
        }
        // 實際會執行的 groupId（指定但產生不出的已被濾掉），只讀取這些 group 的既有資料
        List<String> generatedGroupIds = combinations.stream()
                .map(params -> JsonUtils.replaceValueByJsonPath(groupIdTemplate, params))
                .distinct()
                .toList();
        List<SpiderPaginationDataTO> records = dataService.getBySpiderPaginationIdAndGroupIds(spiderPaginationId,
                generatedGroupIds);
        return executeCombinations(context, combinations, records);
    }

    /**
     * 依序執行各組分頁，結束後（包含失敗時）批次儲存。
     *
     * @param records 這些參數組對應 groupId 的既有資料，用於更新控制與清理
     */
    private List<SpiderPaginationDataTO> executeCombinations(ExecutionContext context,
            List<Map<String, Object>> combinations, List<SpiderPaginationDataTO> records) throws Exception {
        Map<String, Map<String, SpiderPaginationDataTO>> existing = new LinkedHashMap<>();
        records.forEach(record -> existing
                .computeIfAbsent(record.groupId(), groupId -> new LinkedHashMap<>())
                .put(record.dataId(), record));
        Map<String, Map<String, SpiderPaginationDataTO>> pending = new LinkedHashMap<>();
        Set<String> completedGroups = new HashSet<>();
        try {
            for (Map<String, Object> params : combinations) {
                executeGroup(context, params, existing, pending, completedGroups);
            }
        } catch (Exception failure) {
            try {
                persistPages(context, existing, pending, completedGroups);
            } catch (Exception saveFailure) {
                failure.addSuppressed(saveFailure);
            }
            if (failure instanceof ChallengeRequiredException challenge) {
                try {
                    notificationService.notify(challenge.toNotification());
                } catch (Exception notifyFailure) {
                    failure.addSuppressed(notifyFailure);
                }
            }
            throw failure;
        }
        return persistPages(context, existing, pending, completedGroups);
    }

    /**
     * 批次儲存本次結果；不保留歷史時，只清理完整抓取成功的參數組。
     *
     * @param context         本次執行的 pagination ID、設定與連線資訊
     * @param existing        資料庫既有資料；groupId → (dataId → 資料)
     * @param pending         本次抓到、待寫入的資料；groupId → (dataId → 資料)，包含失敗組別已抓到的部分結果
     * @param completedGroups 本次已完整抓完所有分頁的 groupId，不包含被跳過或抓取失敗的組別
     * @return 本次寫入後的資料，包含資料庫產生的時間欄位
     */
    private List<SpiderPaginationDataTO> persistPages(ExecutionContext context,
            Map<String, Map<String, SpiderPaginationDataTO>> existing,
            Map<String, Map<String, SpiderPaginationDataTO>> pending, Set<String> completedGroups) {
        List<SpiderPaginationDataTO> updates = pending.values().stream()
                .flatMap(group -> group.values().stream()).toList();
        if (context.getConfig().isRetainHistory()) {
            return updates.isEmpty() ? List.of() : dataService.updateAll(updates);
        }
        // 已完整抓完的組別中，舊資料存在但本次沒有抓到的 dataId，即為待刪除資料。
        List<SpiderPaginationDataPK> idsToDelete = completedGroups.stream()
                .flatMap(groupId -> existing.getOrDefault(groupId, Map.of()).keySet().stream()
                        .filter(dataId -> !pending.get(groupId).containsKey(dataId))
                        .map(dataId -> new SpiderPaginationDataPK(context.getSpiderPaginationId(), groupId, dataId)))
                .toList();
        return updates.isEmpty() && idsToDelete.isEmpty() ? List.of()
                : dataService.synchronize(updates, idsToDelete);
    }

    /** 設定、Headers 與 Cookies 每次執行只讀取一次，供所有參數組共用。 */
    private ExecutionContext createExecutionContext(String spiderPaginationId, boolean force) {
        SpiderPaginationTO pagination = paginationService.getById(spiderPaginationId);
        if (pagination == null) {
            throw new LsbException(ErrorCode.SPIDER_PAGINATION_NOT_FOUND, "spiderPaginationId", spiderPaginationId);
        }
        SpiderPaginationConfig config = pagination.paginationConfig();
        validate(config);
        var headers = headersService.getByRefIdAndType(spiderPaginationId, Global.HeadersMapType.SPIDER_PAGINATION);
        var cookies = cookieListService.getByRefIdAndType(spiderPaginationId,
                Global.CookieListMapType.SPIDER_PAGINATION);
        ZoneId systemZone = settingService.getSystemTimeZone().toZoneId();
        var context = new ExecutionContext(spiderPaginationId, config, headers, cookies, force, systemZone);
        context.setReplaceValueMaps(executionService.loadReplaceValueMaps(config.getExtractionRuleList(),
                headers == null ? List.of() : List.of(headers), cookies == null ? List.of() : List.of(cookies)));
        context.setHostCredentials(hostCredentialService.getAllMap());
        return context;
    }

    /** 一組參數決定 groupId 與起始 URL；重複網址檢查僅限於這一組。 */
    private void executeGroup(ExecutionContext context, Map<String, Object> params,
            Map<String, Map<String, SpiderPaginationDataTO>> existing,
            Map<String, Map<String, SpiderPaginationDataTO>> pending, Set<String> completedGroups)
            throws Exception {
        String groupId = JsonUtils.replaceValueByJsonPath(context.getConfig().getGroupIdTemplate(), params);
        Map<String, SpiderPaginationDataTO> existingInGroup = existing.getOrDefault(groupId, Map.of());
        Instant lastSuccessTime = updatePolicy.groupLastSuccessTime(existingInGroup.values());
        if (!updatePolicy.shouldUpdate(lastSuccessTime, context.getConfig(), params,
                ZonedDateTime.now(context.getSystemZone()), context.isForce())) {
            return;
        }
        String url = JsonUtils.replaceValueByJsonPath(context.getConfig().getStartUrl(), params);
        // 同一組若再次執行，必須重新完整抓取才能視為成功。
        completedGroups.remove(groupId);
        var visited = new HashSet<String>();
        var nextPageUrlKey = context.getConfig().getNextPageUrlKey();
        // 本組結果直接作為 pending 的內容，失敗時已抓到的部分也會被儲存。
        Map<String, SpiderPaginationDataTO> saved = new LinkedHashMap<>();
        pending.put(groupId, saved);
        while (Utils.isNotBlank(url)) {
            if (!visited.add(url)) {
                throw new LsbException(ErrorCode.SPIDER_PAGINATION_REPEATED_URL,
                        Map.of("groupId", groupId, "url", url));
            }
            DocumentContext result = fetchPage(context, url);
            // 直接使用擷取到的下一頁網址；沒有值或空列表時結束翻頁，單元素列表取該元素。
            Object next = JsonUtils.getValueOrNull(result, nextPageUrlKey);
            if (next instanceof List<?> list) {
                if (list.size() > 1) {
                    throw new LsbException(ErrorCode.SPIDER_PAGINATION_MULTIPLE_NEXT_URL,
                            Map.of("nextPageUrlKey", nextPageUrlKey, "url", url));
                }
                next = list.isEmpty() ? null : list.getFirst();
            }
            // 翻頁期間列表可能變動，同一組內重複的 dataId 保留第一筆。
            collectItems(context, groupId, url, result, existingInGroup).forEach(saved::putIfAbsent);
            url = next != null ? next.toString() : null;
        }
        // 整組翻頁完成才標記成功，資料統一在執行迴圈外儲存。
        Instant completedTime = Instant.now();
        saved.replaceAll((dataId, record) -> new SpiderPaginationDataTO(record.spiderPaginationId(),
                record.groupId(), dataId, record.data(), record.createdTime(), record.updatedTime(), completedTime));
        completedGroups.add(groupId);
    }

    /** 每頁使用新的結果物件，避免缺少下一頁欄位時沿用前頁網址。 */
    private DocumentContext fetchPage(ExecutionContext context, String url) throws Exception {
        DocumentContext result = JsonPath.parse("{}");
        SpiderPaginationConfig config = context.getConfig();
        // 第一筆不等待；後續請求跨參數組也沿用同一個間隔狀態。
        Long interval = context.isHasRequested() ? config.getRequestIntervalMs() : null;
        executionService.executeRequest(url, config.getExtractionRuleMode(), config.getExtractionRuleList(),
                context.getHeaders(), context.getCookies(), result, interval, List.of(), context.getReplaceValueMaps(),
                context.getHostCredentials());
        context.setHasRequested(true);
        return result;
    }

    /**
     * 將一頁的項目陣列逐項轉為資料，不存取資料庫。
     * 輸出為 null 時該頁沒有資料；非陣列輸出視為一筆；物件項目整個作為 data，單一值項目包成 {ruleKey: 值}。
     * 回傳依頁面順序、以 dataId 為 key 的資料；同頁重複的 dataId 保留第一筆。
     */
    private Map<String, SpiderPaginationDataTO> collectItems(ExecutionContext context,
            String groupId, String url, DocumentContext result,
            Map<String, SpiderPaginationDataTO> existingInGroup) {
        SpiderPaginationConfig config = context.getConfig();
        Object output = JsonUtils.getValueOrNull(result, config.getItemRuleKey());
        List<?> items;
        if (output == null) {
            items = List.of();
        } else if (output instanceof List<?> list) {
            items = list;
        } else {
            items = List.of(output);
        }
        Map<String, SpiderPaginationDataTO> collected = new LinkedHashMap<>();
        for (Object item : items) {
            String dataId = readItemId(item, config.getItemIdPath());
            if (Utils.isBlank(dataId)) {
                // itemIdPath 非必填，可能為 null，Map.of 不接受
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("itemIdPath", config.getItemIdPath());
                args.put("itemRuleKey", config.getItemRuleKey());
                args.put("url", url);
                throw new LsbException(ErrorCode.SPIDER_PAGINATION_MISSING_DATA_ID, args);
            }
            Map<String, Object> data = new LinkedHashMap<>();
            if (item instanceof Map<?, ?> map) {
                map.forEach((key, value) -> data.put(String.valueOf(key), value));
            } else {
                data.put(config.getItemRuleKey(), item);
            }
            var existing = existingInGroup.get(dataId);
            collected.putIfAbsent(dataId, new SpiderPaginationDataTO(context.getSpiderPaginationId(), groupId, dataId,
                    data, existing == null ? null : existing.createdTime(), null, null));
        }
        return collected;
    }

    /** idPath 空白時項目本身即為 ID；ID 必須是單一值，物件或陣列視為取不到。 */
    private String readItemId(Object item, String idPath) {
        Object id = item;
        if (Utils.isNotBlank(idPath)) {
            id = item instanceof Map<?, ?> || item instanceof List<?>
                    ? JsonUtils.getValueOrNull(JsonPath.parse(item), idPath)
                    : null;
        }
        return id == null || id instanceof Map<?, ?> || id instanceof List<?> ? null : id.toString();
    }

    /** 開始連線前檢查必要設定。 */
    private void validate(SpiderPaginationConfig config) {
        if (Utils.isNull(config, config.getExtractionRuleMode(), config.getExtractionRuleList())
                || Utils.isBlank(config.getGroupIdTemplate(), config.getStartUrl(), config.getItemRuleKey())) {
            throw new LsbException(ErrorCode.SPIDER_PAGINATION_CONFIG_INCOMPLETE);
        }
        String ruleKey = config.getItemRuleKey();
        if (config.getExtractionRuleList().stream().noneMatch(rule -> ruleKey.equals(rule.getKey()))) {
            throw new LsbException(ErrorCode.SPIDER_PAGINATION_ITEM_RULE_NOT_FOUND, "itemRuleKey", ruleKey);
        }
    }
}
