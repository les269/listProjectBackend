package com.lsb.listProjectBackend.domain.share;

import java.time.Instant;

public record ShareTagValueTO(String shareTagId, String value, Instant updatedTime) {
}
