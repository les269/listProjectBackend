package com.lsb.listProjectBackend.domain.theme;

import java.time.Instant;

import com.lsb.listProjectBackend.utils.Global;

public record ThemeItemMapTO(String headerId, Global.ThemeItemType type, String itemId, Instant updatedTime) {
}
