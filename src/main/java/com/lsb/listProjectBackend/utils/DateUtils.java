package com.lsb.listProjectBackend.utils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;

public class DateUtils {

    public static LocalDateTime addTime(LocalDateTime value, long interval, Global.TimeUnit unit) {
        if (unit == null) {
            throw new IllegalArgumentException("Time unit is required");
        }
        return switch (unit) {
            case YEAR -> value.plusYears(interval);
            case MONTH -> value.plusMonths(interval);
            case WEEK -> value.plusWeeks(interval);
            case DAY -> value.plusDays(interval);
            case HOUR -> value.plusHours(interval);
            case MINUTE -> value.plusMinutes(interval);
            case SECOND -> value.plusSeconds(interval);
            case MILLI_SECOND -> value.plusNanos(Math.multiplyExact(interval, 1_000_000L));
        };
    }

    /**
     * 取得目前時間字串，依指定時區與格式輸出。
     * <p>
     * 若 format 為空，回傳預設的 ISO 格式字串；若 format 非法，回傳空字串。
     * </p>
     */
    public static String getCurrentTimeString(String format, Global.Timezones timezones) {
        ZonedDateTime nowZoned = ZonedDateTime.now(timezones.toZoneId());
        if (Utils.isBlank(format)) {
            return nowZoned.toString();
        }
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(format);
            return nowZoned.format(formatter);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 將時間字串換算到輸出時區後轉換格式。
     * <ul>
     * <li>有 offset 的字串：以字串上的 offset 為準。</li>
     * <li>有時間、沒有 offset：依 sourceTimezone 解讀，為空時視為 UTC。</li>
     * <li>只有日期：不換算時區，視為 sourceTimezone（為空時用 timezone）的當天 00:00。</li>
     * </ul>
     * 任一必要參數為空時原樣回傳 value；解析失敗亦原樣回傳。
     *
     * @param value          原始時間字串
     * @param inputFormat    輸入格式（可為 null，會自動推斷）
     * @param outputFormat   輸出格式
     * @param sourceTimezone 來源時區（可為 null）
     * @param timezone       輸出時區
     */
    public static String convertTimeFormatWithTimeZone(
            String value,
            String inputFormat,
            String outputFormat,
            Global.Timezones sourceTimezone,
            Global.Timezones timezone) {

        if (Utils.isBlank(value) || Utils.isBlank(outputFormat) || timezone == null) {
            return value;
        }

        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(outputFormat);
            ZoneId targetZone = timezone.toZoneId();
            ZonedDateTime result = switch (parseDateTime(value, inputFormat)) {
                case LocalDate date -> date.atStartOfDay(
                        sourceTimezone == null ? targetZone : sourceTimezone.toZoneId());
                case LocalDateTime dateTime -> dateTime.atZone(
                        sourceTimezone == null ? ZoneOffset.UTC : sourceTimezone.toZoneId())
                        .withZoneSameInstant(targetZone);
                case OffsetDateTime dateTime -> dateTime.atZoneSameInstant(targetZone);
                default -> throw new IllegalArgumentException("Unsupported datetime: " + value);
            };
            return result.format(formatter);
        } catch (Exception e) {
            return value;
        }
    }

    /**
     * 將時間字串轉換格式（不換算時區）。
     * <p>
     * 沒有 offset 的字串視為 sourceTimezone 的當地時間（為空時視為 UTC），只影響輸出格式中的時區欄位。
     * value 或 outputFormat 為空時原樣回傳 value；解析失敗亦原樣回傳。
     * </p>
     *
     * @param value          原始時間字串
     * @param inputFormat    輸入格式（可為 null，會自動推斷）
     * @param outputFormat   輸出格式
     * @param sourceTimezone 來源時區（可為 null）
     */
    public static String convertTimeFormat(
            String value,
            String inputFormat,
            String outputFormat,
            Global.Timezones sourceTimezone) {

        if (Utils.isBlank(value) || Utils.isBlank(outputFormat)) {
            return value;
        }

        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern(outputFormat);
            ZoneId sourceZone = sourceTimezone == null ? ZoneOffset.UTC : sourceTimezone.toZoneId();
            ZonedDateTime result = switch (parseDateTime(value, inputFormat)) {
                case LocalDate date -> date.atStartOfDay(sourceZone);
                case LocalDateTime dateTime -> dateTime.atZone(sourceZone);
                case OffsetDateTime dateTime -> dateTime.toZonedDateTime();
                default -> throw new IllegalArgumentException("Unsupported datetime: " + value);
            };
            return result.format(formatter);
        } catch (Exception e) {
            return value;
        }
    }

    /**
     * 解析時間字串，依序嘗試 pattern → OffsetDateTime → LocalDateTime → LocalDate。
     * 回傳型別代表來源字串的精度：OffsetDateTime 有 offset、LocalDateTime 沒有 offset、LocalDate 只有日期。
     */
    static Temporal parseDateTime(String value, String pattern) {

        if (Utils.isNotBlank(pattern)) {
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern(pattern);
            try {
                return OffsetDateTime.parse(value, fmt);
            } catch (Exception ignored) {
            }
            try {
                return LocalDateTime.parse(value, fmt);
            } catch (Exception ignored) {
            }
            try {
                return LocalDate.parse(value, fmt);
            } catch (Exception ignored) {
            }
        }

        try {
            return OffsetDateTime.parse(value);
        } catch (Exception ignored) {
        }

        try {
            return LocalDateTime.parse(value);
        } catch (Exception ignored) {
        }

        try {
            return LocalDate.parse(value);
        } catch (Exception ignored) {
        }

        throw new IllegalArgumentException("Unsupported datetime: " + value);
    }
}
