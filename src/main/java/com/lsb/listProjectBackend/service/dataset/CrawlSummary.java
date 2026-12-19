package com.lsb.listProjectBackend.service.dataset;

/** 爬取成功與查無資料的筆數。 */
record CrawlSummary(int successCount, int noDataCount) {
    static final CrawlSummary EMPTY = new CrawlSummary(0, 0);

    String toMessage() {
        return successCount + noDataCount == 0 ? ""
                : "，爬取成功 " + successCount + " 筆、查無資料 " + noDataCount + " 筆";
    }
}
