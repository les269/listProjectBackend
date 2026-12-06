package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderPaginationParamPreviewTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;

import java.util.List;

public interface SpiderPaginationService {
    List<SpiderPaginationTO> getAll();

    SpiderPaginationTO getById(String spiderPaginationId);

    void update(SpiderPaginationTO req);

    void delete(String spiderPaginationId);

    boolean exists(String spiderPaginationId);

    /** 依目前（未儲存也可）的設定預覽所有參數組合。 */
    List<SpiderPaginationParamPreviewTO> previewParams(SpiderPaginationTO req);
}
