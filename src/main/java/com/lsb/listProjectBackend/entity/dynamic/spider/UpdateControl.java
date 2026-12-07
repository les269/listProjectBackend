package com.lsb.listProjectBackend.entity.dynamic.spider;

import java.time.LocalDateTime;

import com.lsb.listProjectBackend.utils.Global;

import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Data;

@Data
public class UpdateControl {
    @Enumerated(EnumType.STRING)
    private Global.LastUpdateMode lastUpdateMode;
    private LocalDateTime lastUpdateDate;
    // USE_PARAM：以 {{$.key}} 注入參數組成截止時間字串，如 {{$.year}}-12-31 23:59:59.999
    private String lastUpdateTemplate;
    // USE_PARAM：解析 lastUpdateTemplate 結果的格式，如 yyyy-MM-dd HH:mm:ss.SSS；缺少的月／日補 1，時間補 0
    private String lastUpdateFormat;
    // USE_PARAM：截止時間的偏移量，可為負數；空白或 0 不偏移
    private Integer lastUpdateOffset;
    @Enumerated(EnumType.STRING)
    private Global.TimeUnit lastUpdateOffsetUnit;

    @Enumerated(EnumType.STRING)
    private Global.UpdateIntervalMode updateIntervalMode;
    private Integer updateInterval;
    @Enumerated(EnumType.STRING)
    private Global.TimeUnit updateIntervalUnit;
    private String updateIntervalParamKey;
}
