package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.config.datasource.DynamicDataSourceRefresher;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.common.SettingTO;
import com.lsb.listProjectBackend.entity.local.Setting;
import com.lsb.listProjectBackend.mapper.common.SettingMapper;
import com.lsb.listProjectBackend.repository.local.common.SettingRepository;
import com.lsb.listProjectBackend.service.connection.DatabaseConfigService;
import com.lsb.listProjectBackend.service.spider.SpiderJobService;
import com.lsb.listProjectBackend.utils.Global;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** system_time_zone 的讀取、驗證與變更通知。 */
class SettingServiceSystemTimeZoneTest {
    private final SettingRepository settingRepository = mock(SettingRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final SettingServiceImpl service = new SettingServiceImpl(settingRepository,
            mock(DatabaseConfigService.class), mock(DynamicDataSourceRefresher.class), mock(SpiderJobService.class),
            eventPublisher, Mappers.getMapper(SettingMapper.class));

    @Test
    void getSystemTimeZoneReadsTheSetting() {
        storedSystemTimeZone("ASIA_TAIPEI");

        assertEquals(Global.Timezones.ASIA_TAIPEI, service.getSystemTimeZone());
    }

    @Test
    void getSystemTimeZoneFallsBackToUtcWhenMissing() {
        when(settingRepository.findById(Global.SYSTEM_TIME_ZONE_SETTING_NAME)).thenReturn(Optional.empty());

        assertEquals(Global.Timezones.UTC, service.getSystemTimeZone());
    }

    @Test
    void getSystemTimeZoneFallsBackToUtcWhenInvalid() {
        storedSystemTimeZone("Asia/Taipei");

        assertEquals(Global.Timezones.UTC, service.getSystemTimeZone());
    }

    @Test
    void updatingWithInvalidSystemTimeZoneIsRejectedWithoutSaving() {
        storedSystemTimeZone("ASIA_TAIPEI");

        var error = assertThrows(LsbException.class,
                () -> service.updateAll(List.of(systemTimeZone("Asia/Taipei"))));

        assertEquals(ErrorCode.SYSTEM_TIME_ZONE_INVALID, error.getErrorCode());
        verify(settingRepository, never()).saveAll(anyList());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void changingSystemTimeZonePublishesEvent() {
        storedSystemTimeZone("ASIA_TAIPEI");

        service.update(systemTimeZone("AMERICA_NEW_YORK"));

        verify(settingRepository).saveAll(anyList());
        verify(eventPublisher).publishEvent(new SystemTimeZoneChangedEvent(Global.Timezones.AMERICA_NEW_YORK));
    }

    @Test
    void savingSameSystemTimeZoneDoesNotPublishEvent() {
        storedSystemTimeZone("ASIA_TAIPEI");

        service.update(systemTimeZone("ASIA_TAIPEI"));

        verify(settingRepository).saveAll(anyList());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void savingOtherSettingsDoesNotPublishEvent() {
        storedSystemTimeZone("ASIA_TAIPEI");

        service.update(new SettingTO("other", null, "x", true, null, null));

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    private void storedSystemTimeZone(String value) {
        Setting setting = new Setting();
        setting.setName(Global.SYSTEM_TIME_ZONE_SETTING_NAME);
        setting.setValue(value);
        when(settingRepository.findById(Global.SYSTEM_TIME_ZONE_SETTING_NAME)).thenReturn(Optional.of(setting));
    }

    private static SettingTO systemTimeZone(String value) {
        return new SettingTO(Global.SYSTEM_TIME_ZONE_SETTING_NAME, null, value, true, null, null);
    }
}
