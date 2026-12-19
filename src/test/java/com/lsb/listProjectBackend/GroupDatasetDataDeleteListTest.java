package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.entity.dynamic.dataset.GroupDatasetData;
import com.lsb.listProjectBackend.repository.dynamic.dataset.GroupDatasetDataRepository;
import com.lsb.listProjectBackend.service.dataset.GroupDatasetDataServiceImpl;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 以實際 SQLite 執行批次刪除。 */
class GroupDatasetDataDeleteListTest {
    @TempDir
    Path directory;

    @Test
    void deletesOnlyListedKeysOfTheGroup() {
        var configuration = new Configuration()
                .addAnnotatedClass(GroupDatasetData.class)
                .setProperty("hibernate.connection.url", "jdbc:sqlite:" + directory.resolve("delete.sqlite"))
                .setProperty("hibernate.connection.driver_class", "org.sqlite.JDBC")
                .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.connection.pool_size", "1");
        try (var factory = configuration.buildSessionFactory(); var em = factory.createEntityManager()) {
            var rows = new JpaRepositoryFactory(em).getRepository(GroupDatasetDataRepository.class);
            var service = new GroupDatasetDataServiceImpl(rows, null, null);
            em.getTransaction().begin();
            rows.saveAll(List.of(row("a", "one"), row("a", "two"), row("a", "three"), row("b", "one")));
            em.flush();

            assertEquals(2, service.deleteGroupDatasetDataList("a", List.of("one", "two", "two", "missing")));
            assertEquals(0, service.deleteGroupDatasetDataList("a", List.of()));

            assertEquals(List.of("three"), rows.findPrimeValuesByGroupName("a"));
            assertEquals(List.of("one"), rows.findPrimeValuesByGroupName("b"));
            em.getTransaction().commit();
        }
    }

    private GroupDatasetData row(String groupName, String primeValue) {
        var row = new GroupDatasetData();
        row.setGroupName(groupName);
        row.setPrimeValue(primeValue);
        row.setJson(Map.of("id", primeValue));
        return row;
    }
}
