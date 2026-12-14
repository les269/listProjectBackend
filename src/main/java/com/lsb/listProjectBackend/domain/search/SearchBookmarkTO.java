package com.lsb.listProjectBackend.domain.search;

import java.time.Instant;

public record SearchBookmarkTO(String id, String name, Instant createdTime, Instant updatedTime) {
}
