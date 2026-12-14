package com.lsb.listProjectBackend.domain.file;

import java.time.Instant;

public record DiskTO(String disk, Long totalSpace, Long freeSpace, Long usableSpace, Instant updateDate) {
}