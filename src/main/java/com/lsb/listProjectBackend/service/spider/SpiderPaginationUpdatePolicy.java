package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.ParamSetting;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;
import com.lsb.listProjectBackend.entity.dynamic.spider.UpdateControl;
import com.lsb.listProjectBackend.utils.DateUtils;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.JsonUtils;
import com.lsb.listProjectBackend.utils.Utils;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 分頁爬蟲的更新控制。
 * <p>
 * 截止時間（lastUpdateDate、USE_PARAM）是系統時區的牆上時間，因此判斷時把 lastSuccessTime（UTC 時間點）
 * 轉成 now 的時區，整個比較都在同一個時區的當地時間內進行；呼叫端傳入的 now 必須是系統時區。
 */
@Service
public class SpiderPaginationUpdatePolicy {
    /**
     * 群組的上次成功時間，取所有資料中最晚的 lastSuccessTime。
     * <p>
     * 整組成功時，抓到的每一筆都寫入同一個完成時間，因此最晚的時間即上次成功時間；
     * 保留歷史時，已下架的舊資料會留著較早的時間，不能取最早的。
     * <p>
     * 中途失敗時已抓到的資料以 lastSuccessTime = null 寫入。null 資料的 updatedTime 不早於上次成功時間，
     * 代表失敗發生在上次成功之後，回傳 null 要求重抓；較早的 null 資料是之後已成功、但沒再抓到的舊資料，忽略。
     * 沒有資料或從未成功過時也回傳 null。
     */
    public Instant groupLastSuccessTime(Collection<SpiderPaginationDataTO> records) {
        Instant latest = records.stream().map(SpiderPaginationDataTO::lastSuccessTime)
                .filter(Objects::nonNull).max(Instant::compareTo).orElse(null);
        if (latest == null) {
            return null;
        }
        boolean failedAfterLatest = records.stream()
                .filter(record -> record.lastSuccessTime() == null)
                .anyMatch(record -> record.updatedTime() == null || !record.updatedTime().isBefore(latest));
        return failedAfterLatest ? null : latest;
    }

    public boolean shouldUpdate(Instant lastSuccessTime, SpiderPaginationConfig config,
            Map<String, Object> params, ZonedDateTime now, boolean force) {
        if (force || config.getUpdateControl() == null || lastSuccessTime == null) {
            return true;
        }
        LocalDateTime localNow = now.toLocalDateTime();
        LocalDateTime deadline = deadline(config, params);
        LocalDateTime intervalEnd = intervalEnd(LocalDateTime.ofInstant(lastSuccessTime, now.getZone()), config);
        if (deadline != null && localNow.isAfter(deadline)) {
            return false;
        }
        return intervalEnd == null || !intervalEnd.isAfter(localNow);
    }

    /**
     * 不強制執行時，下次可以更新的時間（lastSuccessTime + 更新間隔；已到期時為過去的時間）。
     * 新群組、上次失敗、沒有更新控制或沒有更新間隔時回傳 null（每次執行都會更新）；
     * 已過截止時間，或間隔到期時已超過截止時間時也回傳 null（不會再更新）。
     */
    public Instant nextUpdateTime(Instant lastSuccessTime, SpiderPaginationConfig config,
            Map<String, Object> params, ZonedDateTime now) {
        if (config.getUpdateControl() == null || lastSuccessTime == null) {
            return null;
        }
        LocalDateTime localNow = now.toLocalDateTime();
        LocalDateTime deadline = deadline(config, params);
        LocalDateTime intervalEnd = intervalEnd(LocalDateTime.ofInstant(lastSuccessTime, now.getZone()), config);
        if (intervalEnd == null
                || deadline != null && (localNow.isAfter(deadline) || intervalEnd.isAfter(deadline))) {
            return null;
        }
        return intervalEnd.atZone(now.getZone()).toInstant();
    }

    /**
     * 停止更新的截止時間；沒有設定截止時間時回傳 null。
     * <p>
     * USE_PARAM：以 lastUpdateTemplate 注入參數組成字串（如 {@code {{$.year}}-12-31 23:59:59.999}），
     * 再以 lastUpdateFormat 解析（缺少的月／日補 1，時間補 0），最後加上 lastUpdateOffset / lastUpdateOffsetUnit。
     */
    private LocalDateTime deadline(SpiderPaginationConfig config, Map<String, Object> params) {
        UpdateControl control = config.getUpdateControl();
        if (control.getLastUpdateMode() == Global.LastUpdateMode.FIXED) {
            if (control.getLastUpdateDate() == null)
                throw new IllegalArgumentException("lastUpdateDate is required");
            return control.getLastUpdateDate();
        }
        if (control.getLastUpdateMode() != Global.LastUpdateMode.USE_PARAM) {
            return null;
        }
        if (Utils.isBlank(control.getLastUpdateTemplate()) || Utils.isBlank(control.getLastUpdateFormat())) {
            throw new IllegalArgumentException("USE_PARAM requires lastUpdateTemplate and lastUpdateFormat");
        }
        String text = JsonUtils.replaceValueByJsonPath(control.getLastUpdateTemplate(), params);
        LocalDateTime deadline;
        try {
            TemporalAccessor date = DateTimeFormatter.ofPattern(control.getLastUpdateFormat()).parse(text);
            int year = date.isSupported(ChronoField.YEAR) ? date.get(ChronoField.YEAR)
                    : date.get(ChronoField.YEAR_OF_ERA);
            deadline = LocalDateTime.of(year, component(date, ChronoField.MONTH_OF_YEAR, 1),
                    component(date, ChronoField.DAY_OF_MONTH, 1), component(date, ChronoField.HOUR_OF_DAY, 0),
                    component(date, ChronoField.MINUTE_OF_HOUR, 0), component(date, ChronoField.SECOND_OF_MINUTE, 0),
                    component(date, ChronoField.NANO_OF_SECOND, 0));
        } catch (DateTimeException e) {
            // 範本參照不存在的參數、格式缺少年份或值無法解析時，視為設定錯誤
            throw new IllegalArgumentException("Cannot parse last-update deadline " + text + " with format "
                    + control.getLastUpdateFormat(), e);
        }
        Integer offset = control.getLastUpdateOffset();
        if (offset != null && offset != 0) {
            if (control.getLastUpdateOffsetUnit() == null)
                throw new IllegalArgumentException("lastUpdateOffsetUnit is required when lastUpdateOffset is set");
            deadline = DateUtils.addTime(deadline, offset, control.getLastUpdateOffsetUnit());
        }
        return deadline;
    }

    /** lastSuccessTime 加上更新間隔；沒有設定更新間隔時回傳 null。 */
    private LocalDateTime intervalEnd(LocalDateTime lastSuccessTime, SpiderPaginationConfig config) {
        UpdateControl control = config.getUpdateControl();
        Integer interval;
        Global.TimeUnit unit;
        if (control.getUpdateIntervalMode() == Global.UpdateIntervalMode.FIXED) {
            interval = control.getUpdateInterval();
            unit = control.getUpdateIntervalUnit();
        } else if (control.getUpdateIntervalMode() == Global.UpdateIntervalMode.USE_PARAM) {
            ParamSetting setting = timeParameter(config, control.getUpdateIntervalParamKey());
            interval = setting.getTimeInterval();
            unit = setting.getTimeIntervalUnit();
        } else {
            return null;
        }
        if (interval == null || interval <= 0 || unit == null) {
            throw new IllegalArgumentException("Update interval must be positive with a time unit");
        }
        return DateUtils.addTime(lastSuccessTime, interval, unit);
    }

    private ParamSetting timeParameter(SpiderPaginationConfig config, String key) {
        List<ParamSetting> settings = config.getParamSettings() == null ? List.of() : config.getParamSettings();
        return settings.stream().filter(setting -> key != null && key.equals(setting.getParamKey()))
                .filter(setting -> setting.getType() == Global.ParamType.TIME_RANGE).findFirst()
                .orElseThrow(
                        () -> new IllegalArgumentException("Update control requires a TIME_RANGE parameter: " + key));
    }

    private int component(TemporalAccessor value, ChronoField field, int fallback) {
        return value.isSupported(field) ? value.get(field) : fallback;
    }
}
