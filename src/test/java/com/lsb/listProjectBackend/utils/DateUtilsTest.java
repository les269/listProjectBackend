package com.lsb.listProjectBackend.utils;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

public class DateUtilsTest {

    // ---------- convertTimeFormat ----------

    @Test
    void convertTimeFormat_localDateTime() {
        String result = DateUtils.convertTimeFormat("2024-03-15T10:30:00", null, "yyyy/MM/dd HH:mm", null);
        assertEquals("2024/03/15 10:30", result);
    }

    @Test
    void convertTimeFormat_withInputFormat_localDateTime() {
        // inputFormat 指定為 LocalDateTime 格式
        String result = DateUtils.convertTimeFormat("15-03-2024 10:30", "dd-MM-yyyy HH:mm", "yyyy/MM/dd", null);
        assertEquals("2024/03/15", result);
    }

    @Test
    void convertTimeFormat_withInputFormat_localDate() {
        // inputFormat 指定為 LocalDate 格式
        String result = DateUtils.convertTimeFormat("15/03/2024", "dd/MM/yyyy", "yyyy-MM-dd", null);
        assertEquals("2024-03-15", result);
    }

    @Test
    void convertTimeFormat_withInputFormat_offsetDateTime() {
        // inputFormat 指定為含時區的格式
        String result = DateUtils.convertTimeFormat(
                "2024-03-15T10:30:00+08:00", "yyyy-MM-dd'T'HH:mm:ssXXXXX", "yyyy/MM/dd HH:mm", null);
        assertEquals("2024/03/15 10:30", result);
    }

    @Test
    void convertTimeFormat_offsetDateTime() {
        String result = DateUtils.convertTimeFormat("2024-03-15T10:30:00+08:00", null, "yyyy-MM-dd", null);
        assertEquals("2024-03-15", result);
    }

    @Test
    void convertTimeFormat_localDate() {
        String result = DateUtils.convertTimeFormat("2024-03-15", null, "MM/dd/yyyy", null);
        assertEquals("03/15/2024", result);
    }

    @Test
    void convertTimeFormat_nullValue_returnsNull() {
        assertNull(DateUtils.convertTimeFormat(null, null, "yyyy-MM-dd", null));
    }

    @Test
    void convertTimeFormat_emptyValue_returnsEmpty() {
        assertEquals("", DateUtils.convertTimeFormat("", null, "yyyy-MM-dd", null));
    }

    @Test
    void convertTimeFormat_emptyOutputFormat_returnsValue() {
        assertEquals("2024-03-15", DateUtils.convertTimeFormat("2024-03-15", null, "", null));
    }

    @Test
    void convertTimeFormat_unparseable_returnsValue() {
        assertEquals("not-a-date", DateUtils.convertTimeFormat("not-a-date", null, "yyyy-MM-dd", null));
    }

    // ---------- convertTimeFormatWithTimeZone ----------

    @Test
    void convertTimeFormatWithTimeZone_utcToPlus8() {
        String result = DateUtils.convertTimeFormatWithTimeZone(
                "2024-03-15T02:00:00+00:00", null, "yyyy-MM-dd HH:mm", null, Global.Timezones.GMT_P08);
        assertEquals("2024-03-15 10:00", result);
    }

    @Test
    void convertTimeFormatWithTimeZone_withInputFormat_localDateTime() {
        // 自訂 inputFormat（LocalDateTime），轉換至 UTC+8
        String result = DateUtils.convertTimeFormatWithTimeZone(
                "15-03-2024 02:00", "dd-MM-yyyy HH:mm", "yyyy-MM-dd HH:mm", null, Global.Timezones.GMT_P08);
        assertEquals("2024-03-15 10:00", result);
    }

    @Test
    void convertTimeFormatWithTimeZone_withInputFormat_localDate() {
        // 自訂 inputFormat（LocalDate），只有日期不換算時區：日期不變，時間為 00:00
        String result = DateUtils.convertTimeFormatWithTimeZone(
                "15/03/2024", "dd/MM/yyyy", "yyyy-MM-dd HH:mm", null, Global.Timezones.GMT_P08);
        assertEquals("2024-03-15 00:00", result);
    }

    @Test
    void convertTimeFormatWithTimeZone_localDate_negativeZone_keepsDate() {
        // 原本會被當成 UTC 午夜，換算到 -05:00 後變成前一天
        assertEquals("2026-12-09", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09", null, "yyyy-MM-dd", null, Global.Timezones.GMT_M05));
    }

    @Test
    void convertTimeFormatWithTimeZone_localDate_offsetUsesSourceThenTarget() {
        assertEquals("2026-12-09T00:00:00-05:00", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09", null, "yyyy-MM-dd'T'HH:mm:ssXXX", Global.Timezones.AMERICA_NEW_YORK,
                Global.Timezones.ASIA_TAIPEI));
        assertEquals("2026-12-09T00:00:00+08:00", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09", null, "yyyy-MM-dd'T'HH:mm:ssXXX", null, Global.Timezones.ASIA_TAIPEI));
    }

    @Test
    void convertTimeFormatWithTimeZone_sourceTimezone_localDateTime() {
        assertEquals("2026-12-09 14:30", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09 14:30", "yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm", Global.Timezones.GMT_P08,
                Global.Timezones.GMT_P08));
    }

    @Test
    void convertTimeFormatWithTimeZone_noSourceTimezone_treatsAsUtc() {
        assertEquals("2026-12-09 22:30", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09 14:30", "yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm", null, Global.Timezones.GMT_P08));
    }

    @Test
    void convertTimeFormatWithTimeZone_offsetInValue_ignoresSourceTimezone() {
        assertEquals("22:30", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09T14:30:00Z", null, "HH:mm", Global.Timezones.GMT_P08, Global.Timezones.GMT_P08));
    }

    @Test
    void convertTimeFormatWithTimeZone_newYork_followsDaylightSaving() {
        // 冬令 -05:00
        assertEquals("2026-12-09 22:30", DateUtils.convertTimeFormatWithTimeZone(
                "2026-12-09 09:30", "yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm", Global.Timezones.AMERICA_NEW_YORK,
                Global.Timezones.ASIA_TAIPEI));
        // 夏令 -04:00
        assertEquals("2026-07-09 21:30", DateUtils.convertTimeFormatWithTimeZone(
                "2026-07-09 09:30", "yyyy-MM-dd HH:mm", "yyyy-MM-dd HH:mm", Global.Timezones.AMERICA_NEW_YORK,
                Global.Timezones.ASIA_TAIPEI));
    }

    @Test
    void convertTimeFormatWithTimeZone_daylightSavingGap_shiftsForward() {
        // 2026-03-08 美東 02:00 直接跳到 03:00，02:30 不存在
        assertEquals("03:30", DateUtils.convertTimeFormatWithTimeZone(
                "2026-03-08 02:30", "yyyy-MM-dd HH:mm", "HH:mm", Global.Timezones.AMERICA_NEW_YORK,
                Global.Timezones.AMERICA_NEW_YORK));
    }

    @Test
    void convertTimeFormat_sourceTimezone_onlyAffectsOffsetField() {
        assertEquals("2026-12-09T14:30:00+08:00", DateUtils.convertTimeFormat(
                "2026-12-09 14:30", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ssXXX", Global.Timezones.ASIA_TAIPEI));
        assertEquals("2026-12-09T14:30:00Z", DateUtils.convertTimeFormat(
                "2026-12-09 14:30", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ssXXX", null));
    }

    @Test
    void convertTimeFormatWithTimeZone_nullTimezone_returnsValue() {
        String result = DateUtils.convertTimeFormatWithTimeZone(
                "2024-03-15T10:00:00+08:00", null, "yyyy-MM-dd", null, null);
        assertEquals("2024-03-15T10:00:00+08:00", result);
    }

    @Test
    void convertTimeFormatWithTimeZone_emptyValue_returnsEmpty() {
        assertEquals("", DateUtils.convertTimeFormatWithTimeZone(
                "", null, "yyyy-MM-dd", null, Global.Timezones.GMT_P08));
    }

    @Test
    void convertTimeFormatWithTimeZone_emptyOutputFormat_returnsValue() {
        assertEquals("2024-03-15T10:00:00+08:00", DateUtils.convertTimeFormatWithTimeZone(
                "2024-03-15T10:00:00+08:00", null, "", null, Global.Timezones.GMT_P08));
    }

    @Test
    void convertTimeFormatWithTimeZone_unparseable_returnsValue() {
        assertEquals("not-a-date", DateUtils.convertTimeFormatWithTimeZone(
                "not-a-date", null, "yyyy-MM-dd", null, Global.Timezones.GMT_P08));
    }

    // ---------- parseDateTime ----------

    @Test
    void parseDateTime_withPattern_offsetDateTime() {
        // inputFormat 符合 OffsetDateTime
        assertEquals(OffsetDateTime.parse("2024-03-15T10:30:00+08:00"),
                DateUtils.parseDateTime("2024-03-15T10:30:00+08:00", "yyyy-MM-dd'T'HH:mm:ssXXXXX"));
    }

    @Test
    void parseDateTime_withPattern_localDateTime() {
        // inputFormat 符合 LocalDateTime（無時區）→ 保留為 LocalDateTime，由呼叫端決定時區
        assertEquals(LocalDateTime.parse("2024-03-15T10:30"),
                DateUtils.parseDateTime("15-03-2024 10:30", "dd-MM-yyyy HH:mm"));
    }

    @Test
    void parseDateTime_withPattern_localDate() {
        // inputFormat 符合 LocalDate → 保留為 LocalDate
        assertEquals(LocalDate.parse("2024-03-15"), DateUtils.parseDateTime("15/03/2024", "dd/MM/yyyy"));
    }

    @Test
    void parseDateTime_noPattern_offsetDateTime() {
        assertEquals(OffsetDateTime.parse("2024-03-15T10:30:00+08:00"),
                DateUtils.parseDateTime("2024-03-15T10:30:00+08:00", null));
    }

    @Test
    void parseDateTime_noPattern_localDateTime() {
        assertEquals(LocalDateTime.parse("2024-03-15T10:30"), DateUtils.parseDateTime("2024-03-15T10:30:00", null));
    }

    @Test
    void parseDateTime_noPattern_localDate() {
        assertEquals(LocalDate.parse("2024-03-15"), DateUtils.parseDateTime("2024-03-15", null));
    }

    @Test
    void parseDateTime_unsupported_throws() {
        assertThrows(IllegalArgumentException.class,
                () -> DateUtils.parseDateTime("not-a-date", null));
    }

    @Test
    void parseDateTime_withPattern_wrongPattern_fallsBackToAuto() {
        // pattern 不符，自動推斷 LocalDateTime
        assertEquals(LocalDateTime.parse("2024-03-15T10:30"),
                DateUtils.parseDateTime("2024-03-15T10:30:00", "dd/MM/yyyy"));
    }
}
