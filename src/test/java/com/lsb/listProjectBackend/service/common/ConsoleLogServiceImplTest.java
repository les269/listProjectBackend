package com.lsb.listProjectBackend.service.common;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import com.lsb.listProjectBackend.config.log.ConsoleLogAppender;
import com.lsb.listProjectBackend.config.log.ConsoleLogBuffer;
import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** ConsoleLogBuffer 是全域 static，其他測試也會寫入，因此只比較測試開始後新增的部分。 */
class ConsoleLogServiceImplTest {
    private final NotificationStreamService notificationStreamService = mock(NotificationStreamService.class);
    private final ConsoleLogServiceImpl consoleLogService = new ConsoleLogServiceImpl(notificationStreamService);

    @AfterEach
    void tearDown() {
        consoleLogService.shutdown();
    }

    @Test
    void getRecentReturnsOnlyEntriesAfterSeqInOrder() {
        long before = ConsoleLogBuffer.getLastSeq();
        ConsoleLogBuffer.add(LocalDateTime.now(), "INFO", "test", "main", "first", null);
        ConsoleLogBuffer.add(LocalDateTime.now(), "ERROR", "test", "main", "second", "trace");

        List<ConsoleLogTO> recent = consoleLogService.getRecent(before);

        assertEquals(List.of("first", "second"), recent.stream().map(ConsoleLogTO::message).toList());
        assertEquals(before + 1, recent.getFirst().seq());
        assertEquals("trace", recent.getLast().stackTrace());
        assertTrue(consoleLogService.getRecent(ConsoleLogBuffer.getLastSeq()).isEmpty());
    }

    @Test
    void bufferKeepsOnlyLatestCapacityEntries() {
        for (int i = 0; i < ConsoleLogBuffer.CAPACITY + 10; i++) {
            ConsoleLogBuffer.add(LocalDateTime.now(), "INFO", "test", "main", "line " + i, null);
        }

        List<ConsoleLogTO> all = consoleLogService.getRecent(null);

        assertEquals(ConsoleLogBuffer.CAPACITY, all.size());
        assertEquals("line " + (ConsoleLogBuffer.CAPACITY + 9), all.getLast().message());
        assertEquals(ConsoleLogBuffer.getLastSeq() - ConsoleLogBuffer.CAPACITY + 1, all.getFirst().seq());
    }

    @Test
    @SuppressWarnings("unchecked")
    void pushPendingPublishesNewEntriesOnce() {
        consoleLogService.shutdown();
        consoleLogService.pushPending();
        clearInvocations(notificationStreamService);
        ConsoleLogBuffer.add(LocalDateTime.now(), "WARN", "test", "main", "pushed", null);

        consoleLogService.pushPending();
        consoleLogService.pushPending();

        ArgumentCaptor<List<ConsoleLogTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationStreamService, times(1)).publishConsoleLogs(captor.capture());
        assertEquals("pushed", captor.getValue().getLast().message());
    }

    @Test
    void appenderStoresFormattedMessageAndStackTrace() {
        long before = ConsoleLogBuffer.getLastSeq();
        LoggerContext loggerContext = new LoggerContext();
        ConsoleLogAppender appender = new ConsoleLogAppender();
        appender.setContext(loggerContext);
        appender.start();
        Logger logger = loggerContext.getLogger("console-log-test");
        logger.addAppender(appender);

        logger.error("boom {}", 1, new IllegalStateException("bad"));

        ConsoleLogTO entry = consoleLogService.getRecent(before).stream()
                .filter(consoleLog -> "console-log-test".equals(consoleLog.logger()))
                .findFirst().orElseThrow();
        assertEquals("ERROR", entry.level());
        assertEquals("boom 1", entry.message());
        assertTrue(entry.stackTrace().contains("IllegalStateException: bad"));
    }
}
