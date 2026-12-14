package com.lsb.listProjectBackend.mapper;

import org.mapstruct.MapperConfig;
import org.mapstruct.ReportingPolicy;

/** 所有 mapper 共用：DB 的時間點（LocalDateTime，UTC）與 TO 的 Instant 由 {@link TimeMapper} 轉換。 */
@MapperConfig(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE, uses = TimeMapper.class)
public interface SpringAndIgnoreUnmappedMapperConfig {
}
