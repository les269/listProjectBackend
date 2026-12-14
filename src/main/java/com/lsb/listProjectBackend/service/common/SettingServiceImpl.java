package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.config.DatabaseInitializer;
import com.lsb.listProjectBackend.config.datasource.DynamicDataSourceRefresher;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.connection.DatabaseConfigTO;
import com.lsb.listProjectBackend.domain.common.SettingTO;
import com.lsb.listProjectBackend.entity.local.Setting;
import com.lsb.listProjectBackend.mapper.common.SettingMapper;
import com.lsb.listProjectBackend.repository.local.common.SettingRepository;
import com.lsb.listProjectBackend.service.connection.DatabaseConfigService;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import com.lsb.listProjectBackend.utils.Global;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * local不需要 @UseDynamic or @UseDynamicTx
 * <p>
 * 爬蟲任務進行中禁止切換 dynamic DB：切換資料庫、更改 current_dynamic_database 或重建 dynamic DataSource 都經過
 * {@link SpiderJobService#runWhenIdle}，有進行中的任務時回傳 409。
 * <p>
 * system_time_zone 只接受 {@link Global.Timezones} 的名稱；值改變時發布 {@link SystemTimeZoneChangedEvent}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SettingServiceImpl implements SettingService {
    private final SettingRepository settingRepository;
    private final DatabaseConfigService databaseConfigService;
    private final DynamicDataSourceRefresher dynamicDataSourceRefresher;
    private final SpiderJobService spiderJobService;
    private final ApplicationEventPublisher eventPublisher;

    private final SettingMapper settingMapper;

    @Override
    public List<SettingTO> getAll() {
        return settingMapper.toDomainList(settingRepository.findAll());
    }

    @Override
    public void update(SettingTO to) {
        updateAll(List.of(to));
    }

    /** 內容包含變更後的 current_dynamic_database 時，視同切換資料庫。 */
    @Override
    public void updateAll(List<SettingTO> to) {
        Optional<Global.Timezones> newSystemTimeZone = findSystemTimeZone(to);
        Global.Timezones oldSystemTimeZone = getSystemTimeZone();
        String currentDatabaseId = getCurrentDatabaseId();
        boolean changesDatabase = to.stream()
                .filter(setting -> Global.CURRENT_DYNAMIC_DB_SETTING_NAME.equals(setting.name()))
                .anyMatch(setting -> !Objects.equals(setting.value(), currentDatabaseId));
        if (changesDatabase) {
            spiderJobService.runWhenIdle(() -> settingRepository.saveAll(settingMapper.toEntityList(to)));
        } else {
            settingRepository.saveAll(settingMapper.toEntityList(to));
        }
        newSystemTimeZone
                .filter(systemTimeZone -> systemTimeZone != oldSystemTimeZone)
                .ifPresent(systemTimeZone -> eventPublisher.publishEvent(new SystemTimeZoneChangedEvent(systemTimeZone)));
    }

    /** 取出要寫入的 system_time_zone 並驗證；不合法時拋出 400。 */
    private Optional<Global.Timezones> findSystemTimeZone(List<SettingTO> to) {
        Optional<String> value = to.stream()
                .filter(setting -> Global.SYSTEM_TIME_ZONE_SETTING_NAME.equals(setting.name()))
                .map(SettingTO::value)
                .reduce((first, last) -> last);
        if (value.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(parseTimezone(value.get())
                .orElseThrow(() -> new LsbException(ErrorCode.SYSTEM_TIME_ZONE_INVALID, "value", value.get())));
    }

    @Override
    public SettingTO getByName(String name) {
        return settingMapper.toDomain(settingRepository.findById(name).orElse(null));
    }

    @Override
    public void changeDatabase(SettingTO to) {
        spiderJobService.runWhenIdle(() -> {
            dynamicDataSourceRefresher.refresh();

            DatabaseConfigTO databaseConfigTO = databaseConfigService.getById(to.value());
            if (databaseConfigTO != null) {
                // 根據資料庫類型初始化動態資料庫並執行 dynamic.sql
                DatabaseInitializer.initializeDynamicDatabase(databaseConfigTO);
            }

            Setting setting = settingMapper.toEntity(to);
            settingRepository.save(setting);
        });
    }

    @Override
    public void refreshDynamicDataSource() {
        spiderJobService.runWhenIdle(dynamicDataSourceRefresher::refresh);
    }

    @Override
    public String getCurrentDatabaseId() {
        return settingRepository.findById(Global.CURRENT_DYNAMIC_DB_SETTING_NAME)
                .map(Setting::getValue)
                .filter(Utils::isNotBlank)
                .orElse(Global.DEFAULT_DYNAMIC_DB_KEY);
    }

    @Override
    public Global.Timezones getSystemTimeZone() {
        String value = settingRepository.findById(Global.SYSTEM_TIME_ZONE_SETTING_NAME)
                .map(Setting::getValue)
                .orElse(null);
        Optional<Global.Timezones> systemTimeZone = parseTimezone(value);
        if (systemTimeZone.isEmpty()) {
            log.warn("{} 不存在或不合法（{}），改用 {}", Global.SYSTEM_TIME_ZONE_SETTING_NAME, value,
                    Global.DEFAULT_SYSTEM_TIME_ZONE);
        }
        return systemTimeZone.orElse(Global.DEFAULT_SYSTEM_TIME_ZONE);
    }

    private static Optional<Global.Timezones> parseTimezone(String value) {
        return Arrays.stream(Global.Timezones.values())
                .filter(timezone -> timezone.name().equals(value))
                .findFirst();
    }
}
