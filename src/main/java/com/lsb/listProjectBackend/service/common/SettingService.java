package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.SettingTO;

import java.util.List;

public interface SettingService {
    List<SettingTO> getAll();
    void update(SettingTO to);
    void updateAll(List<SettingTO> to);
    SettingTO getByName(String name);
    void changeDatabase(SettingTO to);

    /** 依 database_config 重新註冊 dynamic 資料庫 targets；有爬蟲任務進行中時拋出 409。 */
    void refreshDynamicDataSource();

    /** 目前選定的 dynamic DB（database_config.config_id）；未設定時回傳預設值。 */
    String getCurrentDatabaseId();
}
