package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.entity.dynamic.common.KeyValue;

import java.time.Instant;
import java.util.List;

public record HostCredentialTO(String host, List<KeyValue> headers, List<KeyValue> cookies,
        Instant updatedTime) {
}
