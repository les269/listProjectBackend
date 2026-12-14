package com.lsb.listProjectBackend.domain.common;

import java.time.Instant;

public record SettingTO(String name, String description, String value, boolean enabled, Instant updatedTime,
        Instant createdTime) {
}
