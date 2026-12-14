package com.lsb.listProjectBackend.domain.schedule;

import java.time.Instant;
import java.util.List;

/**
 * 排程預覽結果。
 *
 * @param description  人類可讀說明，例如「每 1 天執行一次，從 2026-12-01 18:30:00 開始」
 * @param timeZone     實際使用的時區
 * @param nextRunTimes 接下來的執行時間點（UTC），前端可用 timeZone 換算成任務的當地時間
 */
public record LocalSchedulePreviewTO(String description, String timeZone, List<Instant> nextRunTimes) {
}
