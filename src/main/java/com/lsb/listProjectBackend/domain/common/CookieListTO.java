package com.lsb.listProjectBackend.domain.common;

import java.time.Instant;
import java.util.List;

import com.lsb.listProjectBackend.entity.dynamic.common.Cookie;

public record CookieListTO(String cookieId, List<Cookie> list, String description, Instant updatedTime) {
}
