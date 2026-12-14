package com.lsb.listProjectBackend.domain.spider;

import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;

import java.time.Instant;

public record SpiderPaginationTO(String spiderPaginationId, SpiderPaginationConfig paginationConfig,
        Instant createdTime, Instant updatedTime) {
}
