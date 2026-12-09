package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.ConsoleLogTO;

import java.util.List;

public interface ConsoleLogService {
    /** 回傳記憶體中 seq 大於 afterSeq 的主控台 log；afterSeq 為 null 時回傳全部（最多 ConsoleLogBuffer.CAPACITY 行）。 */
    List<ConsoleLogTO> getRecent(Long afterSeq);
}
