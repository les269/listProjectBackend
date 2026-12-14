package com.lsb.listProjectBackend.domain.spider;

import java.time.Instant;
import java.util.Map;

public record SpiderPaginationDataTO(String spiderPaginationId, String groupId, String dataId, Map<String, Object> data,
        Instant createdTime, Instant updatedTime, Instant lastSuccessTime) {
}
