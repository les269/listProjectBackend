package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.repository.dynamic.dataset.DatasetRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.Query;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 以實際 SQLite 執行 {@link DatasetRepository} 的 native SQL，確認 JSON 查詢語法與結果。
 * 資料表定義取自 dynamic.sql，與正式建表一致。
 */
class DatasetRepositoryQueryTest {
    @TempDir
    Path directory;
    private Connection connection;

    @BeforeEach
    void setup() throws Exception {
        connection = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("test.db"));
        String script;
        try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/dynamic.sql"))) {
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String createDataset = Arrays.stream(script.split(";"))
                .filter(x -> x.toLowerCase().matches("(?s).*create table if not exists dataset \\(.*"))
                .findFirst().orElseThrow();
        try (var statement = connection.createStatement()) {
            statement.execute(createDataset);
        }
        insert("anime-2024", "{\"groupName\":\"anime\",\"type\":\"all\"}");
        insert("anime-2000", "{\"groupName\":\"anime\",\"type\":\"all\"}");
        insert("anime-local", "{\"groupName\":\"anime\",\"type\":\"folder\"}");
        insert("movie", "{\"groupName\":\"movie\",\"type\":\"all\"}");
        insert("anime-like", "{\"groupName\":\"anime2\",\"type\":\"all\"}");
    }

    @AfterEach
    void close() throws Exception {
        connection.close();
    }

    private void insert(String name, String config) throws Exception {
        try (var statement = connection.prepareStatement("insert into dataset(name, config) values (?, ?)")) {
            statement.setString(1, name);
            statement.setString(2, config);
            statement.executeUpdate();
        }
    }

    private List<String> run(String method, Class<?>[] types, String... params) throws Exception {
        String sql = DatasetRepository.class.getMethod(method, types).getAnnotation(Query.class).value()
                .replaceAll(":\\w+", "?");
        try (var statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setString(i + 1, params[i]);
            }
            var names = new ArrayList<String>();
            try (var result = statement.executeQuery()) {
                while (result.next()) {
                    names.add(result.getString("name"));
                }
            }
            return names;
        }
    }

    @Test
    void findByGroupNameReturnsOnlyExactGroupOrderedByName() throws Exception {
        assertEquals(List.of("anime-2000", "anime-2024", "anime-local"),
                run("findByGroupName", new Class<?>[] { String.class }, "anime"));
        assertEquals(List.of(), run("findByGroupName", new Class<?>[] { String.class }, "none"));
    }

    @Test
    void findNameListByGroupNameReturnsOnlyExactGroupOrderedByName() throws Exception {
        assertEquals(List.of("anime-2000", "anime-2024", "anime-local"),
                run("findNameListByGroupName", new Class<?>[] { String.class }, "anime"));
        assertEquals(List.of(), run("findNameListByGroupName", new Class<?>[] { String.class }, "none"));
    }

    @Test
    void findByGroupNameAndTypeFiltersType() throws Exception {
        assertEquals(List.of("anime-2000", "anime-2024"),
                run("findByGroupNameAndType", new Class<?>[] { String.class, String.class }, "anime", "all"));
    }
}
