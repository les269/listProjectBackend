package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.config.datasource.DynamicDataSourceRefresher;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.common.SettingTO;
import com.lsb.listProjectBackend.entity.local.Setting;
import com.lsb.listProjectBackend.mapper.common.SettingMapper;
import com.lsb.listProjectBackend.repository.local.common.SettingRepository;
import com.lsb.listProjectBackend.service.connection.DatabaseConfigService;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 爬蟲任務進行中禁止切換 dynamic DB。 */
class SettingServiceDatabaseSwitchTest {
    private final SettingRepository settingRepository = mock(SettingRepository.class);
    private final DatabaseConfigService databaseConfigService = mock(DatabaseConfigService.class);
    private final DynamicDataSourceRefresher dynamicDataSourceRefresher = mock(DynamicDataSourceRefresher.class);
    private final SpiderJobService spiderJobService = mock(SpiderJobService.class);
    private final SettingServiceImpl service = new SettingServiceImpl(settingRepository, databaseConfigService,
            dynamicDataSourceRefresher, spiderJobService, mock(ApplicationEventPublisher.class),
            Mappers.getMapper(SettingMapper.class));

    @BeforeEach
    void setup() {
        Setting current = new Setting();
        current.setName(Global.CURRENT_DYNAMIC_DB_SETTING_NAME);
        current.setValue("db-a");
        when(settingRepository.findById(Global.CURRENT_DYNAMIC_DB_SETTING_NAME)).thenReturn(Optional.of(current));
        doThrow(new LsbException("有爬蟲任務進行中", HttpStatus.CONFLICT)).when(spiderJobService).runWhenIdle(any());
    }

    @Test
    void changeDatabaseIsRejectedWhileJobsAreActive() {
        var error = assertThrows(LsbException.class, () -> service.changeDatabase(setting("db-b")));

        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        verify(dynamicDataSourceRefresher, never()).refresh();
        verify(settingRepository, never()).save(any());
    }

    @Test
    void updatingCurrentDatabaseToAnotherValueIsTreatedAsSwitch() {
        assertThrows(LsbException.class, () -> service.updateAll(List.of(setting("db-b"))));

        verify(settingRepository, never()).saveAll(anyList());
    }

    @Test
    void savingSettingsWithUnchangedDatabaseIsNotBlocked() {
        service.updateAll(List.of(setting("db-a"), new SettingTO("other", null, "x", true, null, null)));

        verify(spiderJobService, never()).runWhenIdle(any());
        verify(settingRepository).saveAll(anyList());
    }

    private static SettingTO setting(String value) {
        return new SettingTO(Global.CURRENT_DYNAMIC_DB_SETTING_NAME, null, value, true, null, null);
    }
}
