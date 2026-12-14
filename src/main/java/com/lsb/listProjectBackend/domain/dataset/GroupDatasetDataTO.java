package com.lsb.listProjectBackend.domain.dataset;

import java.time.Instant;
import java.util.Map;

public record GroupDatasetDataTO(String groupName, String primeValue, Map<String, Object> json,
        Instant createdTime, Instant updatedTime) {
}
