package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.domain.common.SettingTO;

import java.util.List;

public interface SettingService {
    List<SettingTO> getAll();
    void update(SettingTO to);
    void updateAll(List<SettingTO> to);
    SettingTO getByName(String name);
    void changeDatabase(SettingTO to);

    /** 目前選定的 dynamic DB（database_config.config_id）；未設定時回傳預設值。 */
    String getCurrentDatabaseId();
}
