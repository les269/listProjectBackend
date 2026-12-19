package com.lsb.listProjectBackend.service.dataset;

import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;

import java.util.Map;

/**
 * 爬取結果。
 *
 * @param summary  成功與查無資料的筆數
 * @param rowByKey 爬取並儲存後的群組資料；沒有爬取時為傳入的原資料
 */
record CrawlResult(CrawlSummary summary, Map<String, GroupDatasetData> rowByKey) {
}
