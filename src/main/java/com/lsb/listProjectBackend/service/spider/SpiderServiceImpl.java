package com.lsb.listProjectBackend.service.spider;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.SpiderConfigTO;
import com.lsb.listProjectBackend.domain.spider.SpiderItemTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.domain.spider.SpiderReqTO;
import com.lsb.listProjectBackend.domain.common.CookieListTO;
import com.lsb.listProjectBackend.domain.common.HeadersTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTO;
import com.lsb.listProjectBackend.domain.spider.ChallengeRequiredException;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderItemSetting;
import com.lsb.listProjectBackend.entity.dynamic.spider.ExtractionRule;
import com.lsb.listProjectBackend.service.common.CookieListService;
import com.lsb.listProjectBackend.service.common.HeadersService;
import com.lsb.listProjectBackend.service.common.HostCredentialService;
import com.lsb.listProjectBackend.service.common.NotificationService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.JsonUtils;
import com.lsb.listProjectBackend.utils.Utils;
import com.lsb.listProjectBackend.utils.Global.SpiderUrlType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;

@UseDynamic
@Slf4j
@Service
@RequiredArgsConstructor
public class SpiderServiceImpl implements SpiderService {
    private final SpiderConfigService spiderConfigService;
    private final SpiderItemService spiderItemService;
    private final CookieListService cookieListService;
    private final SpiderExecutionService spiderExecutionService;
    private final HeadersService headersService;
    private final SpiderPaginationExecutionService paginationExecutionService;
    private final HostCredentialService hostCredentialService;
    private final NotificationService notificationService;

    @Override
    public List<String> executeBatch(String spiderId, List<SpiderReqTO> requests) throws Exception {
        if (requests.isEmpty()) {
            return List.of();
        }
        SpiderConfigTO config = spiderConfigService.getById(spiderId);
        if (config == null) {
            throw new LsbException(ErrorCode.SPIDER_NOT_FOUND, "spiderId", spiderId);
        }
        // URL-only 爬蟲不接受主鍵：在讀取任何設定或送出請求前就先整批檢查
        if (Boolean.TRUE.equals(config.isUrlBased())
                && requests.stream().anyMatch(request -> Utils.isBlank(request.url()))) {
            throw new LsbException(ErrorCode.SPIDER_PRIME_KEY_NOT_SUPPORTED, "spiderId", spiderId);
        }
        List<SpiderItemTO> items = spiderItemService.getBySpiderId(spiderId);
        var itemIds = items.stream().map(SpiderItemTO::spiderItemId).distinct().toList();
        var cookies = cookieListService.getMapByRefIdsAndType(itemIds, Global.CookieListMapType.SPIDER);
        var headers = headersService.getMapByRefIdsAndType(itemIds, Global.HeadersMapType.SPIDER);
        var replaceValueMaps = loadReplaceValueMaps(items, cookies, headers);
        var hostCredentials = hostCredentialService.getAllMap();
        var results = new ArrayList<String>();
        try {
            for (SpiderReqTO request : requests) {
                if (!results.isEmpty()) {
                    spiderExecutionService.waitForRequestInterval(config.requestIntervalMs());
                }
                // 有 URL 就用 URL 執行，否則使用主鍵
                if (Utils.isNotBlank(request.url())) {
                    results.add(runSpiderItemByUrl(items, request.url(), config.requestIntervalMs(),
                            cookies, headers, replaceValueMaps, hostCredentials));
                } else {
                    results.add(runSpiderItemByPrimeKeyList(items, request.primeKeyList(),
                            config.requestIntervalMs(), cookies, headers, replaceValueMaps, hostCredentials));
                }
            }
        } catch (ChallengeRequiredException e) {
            // 停止後續請求，回傳已完成的結果，由呼叫端保存，下次從中斷處繼續
            log.warn("Batch stopped by challenge page after {} of {} requests. host={}", results.size(),
                    requests.size(), e.getHost());
            notifyChallenge(e);
        }
        return results;
    }

    @Override
    public List<SpiderPaginationDataTO> executePagination(String spiderPaginationId) throws Exception {
        return executePagination(spiderPaginationId, false);
    }

    @Override
    public List<SpiderPaginationDataTO> executePagination(String spiderPaginationId, boolean force) throws Exception {
        return paginationExecutionService.execute(spiderPaginationId, force);
    }

    @Override
    public List<SpiderPaginationDataTO> executePagination(String spiderPaginationId, boolean force, String groupId)
            throws Exception {
        return paginationExecutionService.execute(spiderPaginationId, force, groupId);
    }

    @Override
    public List<SpiderPaginationDataTO> executePaginationGroups(String spiderPaginationId, boolean force,
            List<String> groupIds) throws Exception {
        return paginationExecutionService.executeGroups(spiderPaginationId, force, groupIds);
    }

    @Override
    public String executeByUrl(String spiderId, String url) throws Exception {
        SpiderConfigTO config = spiderConfigService.getById(spiderId);
        if (config == null) {
            throw new LsbException(ErrorCode.SPIDER_NOT_FOUND, "spiderId", spiderId);
        }
        List<SpiderItemTO> itemList = spiderItemService.getBySpiderId(spiderId);

        return runSpiderItemByUrl(itemList, url, config.requestIntervalMs());
    }

    @Override
    public String executeByPrimeKeyList(String spiderId, List<String> primeKeyList) throws Exception {
        SpiderConfigTO config = spiderConfigService.getById(spiderId);
        if (config == null) {
            throw new LsbException(ErrorCode.SPIDER_NOT_FOUND, "spiderId", spiderId);
        }
        if (Boolean.TRUE.equals(config.isUrlBased())) {
            throw new LsbException(ErrorCode.SPIDER_PRIME_KEY_NOT_SUPPORTED, "spiderId", spiderId);
        }
        List<SpiderItemTO> itemList = spiderItemService.getBySpiderId(spiderId);

        return runSpiderItemByPrimeKeyList(itemList, primeKeyList, config.requestIntervalMs());
    }

    @Override
    public String previewExtraction(SpiderItemTO req) {
        DocumentContext result = JsonPath.parse("{}");
        var setting = req.itemSetting();
        var mode = setting.getMode();

        var headerSettings = headersService.getByRefIdAndType(req.spiderItemId(), Global.HeadersMapType.SPIDER);
        var cookieSettings = cookieListService.getByRefIdAndType(req.spiderItemId(), Global.CookieListMapType.SPIDER);
        var replaceValueMaps = spiderExecutionService.loadReplaceValueMaps(setting.getExtractionRuleList(),
                headerSettings == null ? List.of() : List.of(headerSettings),
                cookieSettings == null ? List.of() : List.of(cookieSettings));
        Map<String, String> headers = headerSettings == null ? Map.of()
                : spiderExecutionService.getHeadersMap(headerSettings.list(), null, replaceValueMaps);
        Map<String, String> cookies = cookieSettings == null ? Map.of()
                : spiderExecutionService.getCookieMap(cookieSettings.list(), null, replaceValueMaps);

        switch (mode) {
            case SELECT ->
                spiderExecutionService.useCssSelect(setting.getTestData().getHtml(), cookies, headers,
                        setting.getExtractionRuleList(),
                        result, List.of(), replaceValueMaps);
            case JSON_PATH ->
                spiderExecutionService.useJsonPath(setting.getTestData().getJson(), cookies, headers,
                        setting.getExtractionRuleList(), result, List.of(), replaceValueMaps);
            default -> throw new LsbException(ErrorCode.EXTRACTION_MODE_UNSUPPORTED, "mode", mode);
        }
        return result.jsonString();
    }

    @Override
    public String previewExtractionWithFile(MultipartFile file, SpiderItemTO setting) throws Exception {
        // 這裡可以根據需要處理上傳的文件，例如解析文件內容
        byte[] fileContent = file.getBytes();
        // 可以將文件內容與設定一起傳遞給相應的處理方法
        String fileContentString = new String(fileContent);
        var mode = setting.itemSetting().getMode();
        var testData = setting.itemSetting().getTestData();
        switch (mode) {
            case SELECT ->
                testData.setHtml(fileContentString);
            case JSON_PATH ->
                testData.setJson(fileContentString);
            default -> throw new LsbException(ErrorCode.EXTRACTION_MODE_UNSUPPORTED, "mode", mode);
        }
        return previewExtraction(setting);
    }

    private String runSpiderItemByUrl(List<SpiderItemTO> itemList, String url, Long requestIntervalMs)
            throws Exception {
        var itemIds = itemList.stream().map(SpiderItemTO::spiderItemId).distinct().toList();
        var cookieMap = cookieListService.getMapByRefIdsAndType(itemIds,
                Global.CookieListMapType.SPIDER);
        var headersMap = headersService.getMapByRefIdsAndType(itemIds, Global.HeadersMapType.SPIDER);
        try {
            return runSpiderItemByUrl(itemList, url, requestIntervalMs, cookieMap, headersMap,
                    loadReplaceValueMaps(itemList, cookieMap, headersMap), hostCredentialService.getAllMap());
        } catch (ChallengeRequiredException e) {
            notifyChallenge(e);
            throw e;
        }
    }

    private String runSpiderItemByUrl(List<SpiderItemTO> itemList, String url, Long requestIntervalMs,
            Map<String, CookieListTO> cookieMap, Map<String, HeadersTO> headersMap,
            Map<String, Map<String, Object>> replaceValueMaps, Map<String, HostCredentialTO> hostCredentials)
            throws Exception {
        DocumentContext result = JsonPath.parse("{}");
        boolean firstConnection = true;
        boolean hasRequested = false;
        for (SpiderItemTO item : itemList) {
            String currentUrl = "";
            SpiderItemSetting setting = item.itemSetting();
            // 判斷是否為第一次連線且設定為使用URL時要跳過的參數SkipWhenUsingUrl
            if (firstConnection && setting.isSkipWhenUsingUrl()) {
                continue;
            }
            // 非第一次連線但設定為BY_PRIME_KEY時跳過
            if (!firstConnection && SpiderUrlType.BY_PRIME_KEY.equals(setting.getUrlType())) {
                continue;
            }
            if (firstConnection) {
                currentUrl = url;
                firstConnection = false;
            } else {
                currentUrl = JsonUtils.replaceValueByJsonPath(setting.getUrl(), result.json());
            }
            executeItemSafely(item, currentUrl, headersMap.get(item.spiderItemId()),
                    cookieMap.get(item.spiderItemId()), result, hasRequested ? requestIntervalMs : null,
                    List.of(), replaceValueMaps, hostCredentials);
            hasRequested = hasRequested || Utils.isNotBlank(currentUrl);
        }
        return result.jsonString();
    }

    private String runSpiderItemByPrimeKeyList(List<SpiderItemTO> itemList, List<String> primeKeyList,
            Long requestIntervalMs)
            throws Exception {
        var itemIds = itemList.stream().map(SpiderItemTO::spiderItemId).distinct().toList();
        var cookieMap = cookieListService.getMapByRefIdsAndType(itemIds,
                Global.CookieListMapType.SPIDER);
        var headersMap = headersService.getMapByRefIdsAndType(itemIds, Global.HeadersMapType.SPIDER);
        try {
            return runSpiderItemByPrimeKeyList(itemList, primeKeyList, requestIntervalMs, cookieMap, headersMap,
                    loadReplaceValueMaps(itemList, cookieMap, headersMap), hostCredentialService.getAllMap());
        } catch (ChallengeRequiredException e) {
            notifyChallenge(e);
            throw e;
        }
    }

    private String runSpiderItemByPrimeKeyList(List<SpiderItemTO> itemList, List<String> primeKeyList,
            Long requestIntervalMs, Map<String, CookieListTO> cookieMap, Map<String, HeadersTO> headersMap,
            Map<String, Map<String, Object>> replaceValueMaps, Map<String, HostCredentialTO> hostCredentials)
            throws Exception {
        DocumentContext result = JsonPath.parse("{}");
        boolean hasRequested = false;
        for (SpiderItemTO item : itemList) {
            String currentUrl = "";
            SpiderItemSetting setting = item.itemSetting();
            // 判斷是否為第一次連線且設定為使用URL時要跳過的參數SkipWhenUsingUrl
            if (SpiderUrlType.BY_PRIME_KEY.equals(setting.getUrlType())) {
                currentUrl = JsonUtils.replaceValueByJsonPath(setting.getUrl(), primeKeyList);
            } else if (SpiderUrlType.BY_PARAMS.equals(setting.getUrlType())) {
                currentUrl = JsonUtils.replaceValueByJsonPath(setting.getUrl(), result.json());
            }
            executeItemSafely(item, currentUrl, headersMap.get(item.spiderItemId()),
                    cookieMap.get(item.spiderItemId()), result, hasRequested ? requestIntervalMs : null,
                    primeKeyList, replaceValueMaps, hostCredentials);
            hasRequested = hasRequested || Utils.isNotBlank(currentUrl);
        }
        return result.jsonString();
    }

    /**
     * 單一步驟失敗時保留已擷取的資料，繼續後續步驟與批次中的其他筆資料。
     * 被驗證頁擋下時直接拋出，中斷整個爬蟲。
     */
    private void executeItemSafely(SpiderItemTO item, String url, HeadersTO headers, CookieListTO cookies,
            DocumentContext result, Long requestIntervalMs, List<String> initialKeys,
            Map<String, Map<String, Object>> replaceValueMaps, Map<String, HostCredentialTO> hostCredentials)
            throws InterruptedException {
        var setting = item.itemSetting();
        try {
            spiderExecutionService.executeRequest(url, setting.getMode(), setting.getExtractionRuleList(),
                    headers, cookies, result, requestIntervalMs, initialKeys, replaceValueMaps, hostCredentials);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (ChallengeRequiredException e) {
            throw e;
        } catch (java.io.IOException | RuntimeException e) {
            log.warn("Spider item failed; continuing with collected data. itemId={}, url={}",
                    item.spiderItemId(), url, e);
        }
    }

    /** 寫入通知；失敗時記錄並附加到原本的例外，不影響爬蟲的中斷流程。 */
    private void notifyChallenge(ChallengeRequiredException challenge) {
        try {
            notificationService.notify(challenge.toNotification());
        } catch (RuntimeException e) {
            log.error("Failed to save challenge notification. host={}", challenge.getHost(), e);
            challenge.addSuppressed(e);
        }
    }

    private Map<String, Map<String, Object>> loadReplaceValueMaps(List<SpiderItemTO> items,
            Map<String, CookieListTO> cookies, Map<String, HeadersTO> headers) {
        var rules = new ArrayList<ExtractionRule>();
        for (var item : items) {
            if (item.itemSetting().getExtractionRuleList() != null) {
                rules.addAll(item.itemSetting().getExtractionRuleList());
            }
        }
        return spiderExecutionService.loadReplaceValueMaps(rules,
                new ArrayList<>(headers.values()), new ArrayList<>(cookies.values()));
    }
}
