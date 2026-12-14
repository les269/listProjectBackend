package com.lsb.listProjectBackend.domain.search;

import java.time.Instant;

public record SearchBookmarkItemTO(String id, String value, Integer seq, Instant createdTime,
        Instant updatedTime) {
}
