package com.lsb.listProjectBackend.domain.spider;

import java.util.List;
import java.util.Set;

/**
 * 批次爬蟲的結果。
 *
 * @param results       已執行完的結果 JSON，順序與請求相同；中途停止時筆數較少，
 *                      索引等於 results.size() 的請求就是失敗的那一筆，之後的都未執行
 * @param noDataIndexes results 中查無資料的索引：有步驟回應 404 / 410，或網址組不出來，內容可能不完整
 * @param stopReason    中途停止的原因；全部執行完時為 null
 */
public record SpiderBatchResultTO(List<String> results, Set<Integer> noDataIndexes, String stopReason) {
}
