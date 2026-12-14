package com.lsb.listProjectBackend.domain.spider;

import java.time.Instant;

public record SpiderMappingTO(String spiderId, Integer executionOrder, String spiderItemId, Instant updatedTime) {
}