package com.lsb.listProjectBackend.domain.connection;

import java.time.Instant;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
public record ApiRequestConfigTO(
        String apiId,
        String description,
        ApiRequestSettings config,
        Instant createdTime,
        Instant updatedTime) {
}
