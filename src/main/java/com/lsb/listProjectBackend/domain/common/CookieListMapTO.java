package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.utils.Global;

import java.time.Instant;

public record CookieListMapTO(String refId, Global.CookieListMapType type, String cookieId, Instant updatedTime) {
}
