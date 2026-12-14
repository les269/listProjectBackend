package com.lsb.listProjectBackend.domain.dataset;

import java.time.Instant;

import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetConfig;

public record GroupDatasetTO(String groupName, GroupDatasetConfig config, Instant createdTime,
        Instant updatedTime) {
}
