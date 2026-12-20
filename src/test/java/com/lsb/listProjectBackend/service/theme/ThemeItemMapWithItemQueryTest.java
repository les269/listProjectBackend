package com.lsb.listProjectBackend.service.theme;

import com.lsb.listProjectBackend.domain.theme.ThemeItemMapWithItemTO;
import com.lsb.listProjectBackend.mapper.theme.ThemeItemMapper;
import com.lsb.listProjectBackend.repository.dynamic.theme.ThemeItemMapRepository;
import com.lsb.listProjectBackend.repository.dynamic.theme.ThemeItemMapWithItem;
import com.lsb.listProjectBackend.utils.Global.ThemeItemType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mapstruct.factory.Mappers;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 以實際 SQLite 與 JPA 執行 JOIN 查詢，確認欄位能對應到 projection 與 TO。 */
class ThemeItemMapWithItemQueryTest {
    @TempDir
    Path directory;
    private LocalContainerEntityManagerFactoryBean factoryBean;
    private EntityManager entityManager;
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setup() {
        var dataSource = new DriverManagerDataSource("jdbc:sqlite:" + directory.resolve("test.db"));
        var populator = new ResourceDatabasePopulator(new ClassPathResource("dynamic.sql"));
        populator.execute(dataSource);
        jdbcTemplate = new JdbcTemplate(dataSource);

        factoryBean = new LocalContainerEntityManagerFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setPackagesToScan("com.lsb.listProjectBackend.entity.dynamic.theme");
        factoryBean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factoryBean.getJpaPropertyMap().put("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect");
        factoryBean.afterPropertiesSet();
        entityManager = factoryBean.getObject().createEntityManager();
    }

    @AfterEach
    void close() {
        entityManager.close();
        factoryBean.destroy();
    }

    @Test
    void returnsOnlyRequestedTypeAndSkipsMissingItems() {
        insertItem("shared", "IMAGE", "{\"key\":\"image\"}");
        insertItem("shared", "LABEL", "{\"key\":\"label\"}");
        insertItem("unused", "IMAGE", "{}");
        insertMap("shared", "header-1", "IMAGE");
        insertMap("shared", "header-2", "IMAGE");
        insertMap("shared", "header-1", "LABEL");
        insertMap("deleted", "header-3", "IMAGE");

        var repository = new JpaRepositoryFactory(entityManager).getRepository(ThemeItemMapRepository.class);
        List<ThemeItemMapWithItem> maps = repository.findAllWithItemByType("IMAGE");
        var result = Mappers.getMapper(ThemeItemMapper.class).toMapWithItem(maps).stream()
                .sorted(Comparator.comparing(ThemeItemMapWithItemTO::headerId))
                .toList();

        assertEquals(List.of("header-1", "header-2"),
                result.stream().map(ThemeItemMapWithItemTO::headerId).toList());
        var first = result.getFirst();
        assertEquals("shared", first.itemId());
        assertEquals(ThemeItemType.IMAGE, first.type());
        assertEquals("image", first.json().get("key").asString());
    }

    private void insertItem(String itemId, String type, String json) {
        jdbcTemplate.update("INSERT INTO theme_item(item_id, type, json) VALUES (?, ?, ?)", itemId, type, json);
    }

    private void insertMap(String itemId, String headerId, String type) {
        jdbcTemplate.update("INSERT INTO theme_item_map(item_id, header_id, type) VALUES (?, ?, ?)",
                itemId, headerId, type);
    }
}
