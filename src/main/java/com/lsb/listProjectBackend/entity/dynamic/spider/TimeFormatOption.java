package com.lsb.listProjectBackend.entity.dynamic.spider;

import com.lsb.listProjectBackend.utils.Global;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Data;

@Data
public class TimeFormatOption {
    private String format;
    private String formatParsed;
    @Enumerated(EnumType.STRING)
    private Global.Timezones timezones;
    /** 來源時區：只用於沒有 offset 的來源字串，為空時視為 UTC。 */
    @Enumerated(EnumType.STRING)
    private Global.Timezones sourceTimezones;
    private boolean skipTimezoneConversion;
}
