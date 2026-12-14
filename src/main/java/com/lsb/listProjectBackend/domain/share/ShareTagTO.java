package com.lsb.listProjectBackend.domain.share;

import java.time.Instant;

public record ShareTagTO(String shareTagId, String shareTagName, Instant updatedTime) {
}