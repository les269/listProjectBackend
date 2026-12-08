package com.lsb.listProjectBackend.controller.common;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.service.common.SettingService;

@CrossOrigin("*")
@RestController
@RequestMapping("/api/sys")
@RequiredArgsConstructor
public class SysController {
    private final JdbcTemplate jdbcTemplate;
    private final SettingService settingService;

    /**
     * 檢查 local DB（local.sqlite）是否存活。
     * 使用預設 JdbcTemplate，綁定 @Primary 的 local DataSource。
     */
    @GetMapping("/is-alive")
    public ResponseEntity<String> isAlive() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return new ResponseEntity<>("Database is alive", HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>("Database is down: " + e.getMessage(), HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    /**
     * 依 local DB 的 {@code database_config} 重新註冊 dynamic 資料庫 targets。
     * {@code database_config} 變動後可呼叫此 API 進行 refresh。
     * 有爬蟲任務進行中時回傳 409，避免重建連線中斷正在執行的任務。
     */
    @PostMapping("/refresh-dynamic-datasource")
    public ResponseEntity<String> refreshDynamicDatasource() {
        try {
            settingService.refreshDynamicDataSource();
            return new ResponseEntity<>("Dynamic datasource refreshed", HttpStatus.OK);
        } catch (LsbException e) {
            throw e;
        } catch (Exception e) {
            return new ResponseEntity<>("Refresh failed: " + e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
