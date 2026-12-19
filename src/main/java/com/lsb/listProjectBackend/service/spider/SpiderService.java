package com.lsb.listProjectBackend.service.spider;

import java.util.List;

import org.springframework.web.multipart.MultipartFile;

import com.lsb.listProjectBackend.domain.spider.SpiderBatchResultTO;
import com.lsb.listProjectBackend.domain.spider.SpiderItemTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.domain.spider.SpiderReqTO;

public interface SpiderService {

    /**
     * Loads configuration once before executing requests in order without database access in the loop.
     * 任何一筆失敗就停止並回傳已完成的結果與原因；遇到驗證頁時另外寫入通知。
     * 查無資料（404 / 410、網址組不出來）不算失敗，標記後繼續下一筆。
     */
    SpiderBatchResultTO executeBatch(String spiderId, List<SpiderReqTO> requests) throws Exception;

    List<SpiderPaginationDataTO> executePagination(String spiderPaginationId) throws Exception;

    List<SpiderPaginationDataTO> executePagination(String spiderPaginationId, boolean force) throws Exception;

    /** groupId 空白時執行全部參數組，否則只執行產生該 groupId 的參數組。 */
    List<SpiderPaginationDataTO> executePagination(String spiderPaginationId, boolean force, String groupId)
            throws Exception;

    /** groupIds 為 null 時執行全部參數組；否則只執行產生這些 groupId 的參數組，產生不出的略過。 */
    List<SpiderPaginationDataTO> executePaginationGroups(String spiderPaginationId, boolean force,
            List<String> groupIds) throws Exception;

    /**
     * 執行爬蟲流程 - 基於 URL
     *
     * @param spiderId 爬蟲配置 ID
     * @param url      輸入 URL
     * @return 爬蟲結果
     */
    String executeByUrl(String spiderId, String url) throws Exception;

    /**
     * 執行爬蟲流程 - 基於主鍵陣列
     *
     * @param spiderId     爬蟲配置 ID
     * @param primeKeyList 主鍵陣列
     * @return 爬蟲結果
     */
    String executeByPrimeKeyList(String spiderId, List<String> primeKeyList) throws Exception;

    /**
     * 預覽抽取結果（單一設定，不連線）
     *
     * @param req 抽取設定
     * @return 預覽結果
     */
    String previewExtraction(SpiderItemTO req);

    String previewExtractionWithFile(MultipartFile file, SpiderItemTO setting) throws Exception;
}
