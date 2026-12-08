package com.lsb.listProjectBackend.service.spider;

/** 爬蟲背景任務的執行內容，在背景執行緒呼叫；回傳成功時的結果說明。 */
@FunctionalInterface
public interface SpiderJobTask {
    String run() throws Exception;
}
