package com.lsb.listProjectBackend.mapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * DB 的時間點（LocalDateTime，UTC）與 TO 的 Instant 互轉，由 {@link SpringAndIgnoreUnmappedMapperConfig} 套用到所有 mapper。
 * <p>
 * 方法是 static，MapStruct 會直接呼叫，不需要注入；{@code Mappers.getMapper} 建立的 mapper 也能使用。
 * 牆上時間（例如排程的 startTime）在 entity 與 TO 都是 LocalDateTime，不會經過這裡。
 */
public final class TimeMapper {

    private TimeMapper() {
    }

    public static Instant toInstant(LocalDateTime utcDateTime) {
        return utcDateTime == null ? null : utcDateTime.toInstant(ZoneOffset.UTC);
    }

    public static LocalDateTime toUtcDateTime(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
