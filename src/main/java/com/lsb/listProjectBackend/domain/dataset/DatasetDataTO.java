package com.lsb.listProjectBackend.domain.dataset;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record DatasetDataTO(String datasetName, List<Map<String, Object>> data, Instant createdTime,
        Instant updatedTime) {
}
