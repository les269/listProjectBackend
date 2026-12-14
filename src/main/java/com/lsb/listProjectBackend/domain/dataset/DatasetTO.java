package com.lsb.listProjectBackend.domain.dataset;

import java.time.Instant;

import com.lsb.listProjectBackend.entity.dynamic.dataset.DatasetConfig;

public record DatasetTO(String name, DatasetConfig config, Instant createdTime, Instant updatedTime) {
}
