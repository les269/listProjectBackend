package com.lsb.listProjectBackend.domain.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ErrorCodeTest {

    @Test
    void argNamesFollowPlaceholderOrderThenExtraArgs() {
        assertEquals(List.of("host", "url"), ErrorCode.CHALLENGE_REQUIRED.getArgNames());
        assertEquals(List.of("description", "jobId"), ErrorCode.SPIDER_JOB_ALREADY_FINISHED.getArgNames());
        assertEquals(List.of("count", "jobs"), ErrorCode.SPIDER_JOB_ACTIVE.getArgNames());
        assertEquals(List.of(), ErrorCode.HOST_REQUIRED.getArgNames());
    }
}
