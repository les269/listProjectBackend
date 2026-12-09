package com.lsb.listProjectBackend.domain.common;

import java.time.LocalDateTime;

/** 主控台的一行 log；seq 由 1 起遞增，前端以最後收到的 seq 補抓漏掉的內容。stackTrace 沒有例外時為 null。 */
public record ConsoleLogTO(long seq, LocalDateTime time, String level, String logger, String thread, String message,
        String stackTrace) {
}
