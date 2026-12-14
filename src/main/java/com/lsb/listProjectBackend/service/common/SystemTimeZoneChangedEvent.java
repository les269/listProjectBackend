package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.utils.Global;

/** system_time_zone 的值改變後發布，排程依新的時區重新註冊。 */
public record SystemTimeZoneChangedEvent(Global.Timezones systemTimeZone) {
}
