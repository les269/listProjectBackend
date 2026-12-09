package com.lsb.listProjectBackend.config.log;

import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 主控台 log 的記憶體環狀緩衝，只保留最近 {@link #CAPACITY} 行，重啟即清空。
 * 由 logback 建立的 {@link ConsoleLogAppender} 寫入，Spring 尚未啟動時就開始收集，因此做成 static。
 */
public final class ConsoleLogBuffer {
    public static final int CAPACITY = 2000;

    private static final Deque<ConsoleLogTO> ENTRIES = new ArrayDeque<>(CAPACITY);
    private static long lastSeq;

    private ConsoleLogBuffer() {
    }

    public static synchronized void add(LocalDateTime time, String level, String logger, String thread,
            String message, String stackTrace) {
        if (ENTRIES.size() >= CAPACITY) {
            ENTRIES.removeFirst();
        }
        lastSeq++;
        ENTRIES.addLast(new ConsoleLogTO(lastSeq, time, level, logger, thread, message, stackTrace));
    }

    /** 回傳 seq 大於 afterSeq 的所有行；afterSeq 為 null 時回傳整個緩衝。 */
    public static synchronized List<ConsoleLogTO> getAfter(Long afterSeq) {
        long after = afterSeq == null ? 0 : afterSeq;
        List<ConsoleLogTO> result = new ArrayList<>();
        // 倒序，因為要從最新的 log 開始找
        var iterator = ENTRIES.descendingIterator();
        while (iterator.hasNext()) {
            ConsoleLogTO entry = iterator.next();
            if (entry.seq() <= after) {
                break;
            }
            result.add(entry);
        }
        // 反轉回正序
        return result.reversed();
    }

    public static synchronized long getLastSeq() {
        return lastSeq;
    }
}
