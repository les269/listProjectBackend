package com.lsb.listProjectBackend.domain.common;

import java.time.Instant;
import java.util.Map;

public record ReplaceValueMapTO(String name, Map<String, Object> map, Instant createdTime,
        Instant updatedTime) {
}
