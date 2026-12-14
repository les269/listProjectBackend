package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.utils.Global;

import java.time.Instant;

public record HeadersMapTO(String refId, Global.HeadersMapType type, String headersId, Instant updatedTime) {
}
