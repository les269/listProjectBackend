package com.lsb.listProjectBackend.domain.common;

import com.lsb.listProjectBackend.domain.spider.ChallengeRequiredException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LsbExceptionTest {

    @Test
    void errorCodeDecidesStatusAndFormatsDefaultMessage() {
        var exception = new ChallengeRequiredException("example.com", "https://example.com/a");

        assertEquals(ErrorCode.CHALLENGE_REQUIRED, exception.getErrorCode());
        assertEquals(HttpStatus.PRECONDITION_REQUIRED, exception.getStatus());
        assertEquals("example.com 需要驗證，請更新該 host 的憑證", exception.getMessage());
        assertEquals(Map.of("host", "example.com", "url", "https://example.com/a"), exception.getArgs());
    }

    @Test
    void argsAllowNullValuesAndAreImmutable() {
        var args = new HashMap<String, Object>();
        args.put("detail", null);
        var exception = new LsbException(ErrorCode.GENERIC, args);

        assertEquals("null", exception.getMessage());
        assertTrue(exception.getArgs().containsKey("detail"));
        assertThrows(UnsupportedOperationException.class, () -> exception.getArgs().put("other", 1));
    }

    @Test
    void collectionArgsAreJoinedInDefaultMessageButKeptAsList() {
        var exception = new LsbException(ErrorCode.SPIDER_JOB_ACTIVE, Map.of("count", 2, "jobs", List.of("a", "b")));

        assertEquals(HttpStatus.CONFLICT, exception.getStatus());
        assertEquals("有 2 個爬蟲任務進行中，請等待完成後再操作: a、b", exception.getMessage());
        assertEquals(List.of("a", "b"), exception.getArgs().get("jobs"));
    }

    @Test
    void singleArgConstructorAcceptsNull() {
        var exception = new LsbException(ErrorCode.DATASET_NOT_FOUND, "datasetName", null);

        assertEquals("找不到資料集: null", exception.getMessage());
        assertTrue(exception.getArgs().containsKey("datasetName"));
    }

    @Test
    @SuppressWarnings("deprecation")
    void legacyMessageBecomesGenericWithDetail() {
        var exception = new LsbException("找不到", HttpStatus.NOT_FOUND);

        assertEquals(ErrorCode.GENERIC, exception.getErrorCode());
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatus());
        assertEquals("找不到", exception.getMessage());
        assertEquals(Map.of("detail", "找不到"), exception.getArgs());
    }

    @Test
    @SuppressWarnings("deprecation")
    void legacyNullMessageHasNoArgs() {
        var exception = new LsbException((String) null, new RuntimeException());

        assertEquals(ErrorCode.GENERIC, exception.getErrorCode());
        assertTrue(exception.getArgs().isEmpty());
    }
}
