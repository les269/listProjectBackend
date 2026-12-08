package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.config.DatabaseInitializer;
import com.lsb.listProjectBackend.config.datasource.DynamicDataSourceRefresher;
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
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * local不需要 @UseDynamic or @UseDynamicTx
 * <p>
 * 爬蟲任務進行中禁止切換 dynamic DB：切換資料庫、更改 current_dynamic_database 或重建 dynamic DataSource 都經過
 * {@link SpiderJobService#runWhenIdle}，有進行中的任務時回傳 409。
 */
@Service
@RequiredArgsConstructor
public class SettingServiceImpl implements SettingService {
    private final SettingRepository settingRepository;
    private final DatabaseConfigService databaseConfigService;
    private final DynamicDataSourceRefresher dynamicDataSourceRefresher;
    private final SpiderJobService spiderJobService;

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
        String currentDatabaseId = getCurrentDatabaseId();
        boolean changesDatabase = to.stream()
                .filter(setting -> Global.CURRENT_DYNAMIC_DB_SETTING_NAME.equals(setting.name()))
                .anyMatch(setting -> !Objects.equals(setting.value(), currentDatabaseId));
        if (changesDatabase) {
            spiderJobService.runWhenIdle(() -> settingRepository.saveAll(settingMapper.toEntityList(to)));
        } else {
            settingRepository.saveAll(settingMapper.toEntityList(to));
        }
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
}
