package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.utils.Global;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

import java.util.TimeZone;

@SpringBootApplication
public class ListProjectBackendApplication extends SpringBootServletInitializer {

	public static void main(String[] args) {
		// 固定 JVM 時區，避免部署機器的時區設定影響 LocalDateTime 寫入 DB 的值
		TimeZone.setDefault(TimeZone.getTimeZone(Global.SERVER_TIME_ZONE));
		SpringApplication.run(ListProjectBackendApplication.class, args);
	}
	@Override
	protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
		return application.sources(ListProjectBackendApplication.class);
	}
}
