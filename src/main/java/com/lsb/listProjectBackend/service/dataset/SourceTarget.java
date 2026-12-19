package com.lsb.listProjectBackend.service.dataset;

import java.util.List;

/** 爬取目標：primeKeyList 第一個值為主鍵；url 不為 null 時以 URL 執行，否則以主鍵執行。 */
record SourceTarget(List<String> primeKeyList, String url) {
    String key() {
        return primeKeyList.getFirst();
    }
}
