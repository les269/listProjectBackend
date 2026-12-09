package com.lsb.listProjectBackend;

import com.lsb.listProjectBackend.config.OpenApiErrorCodeConfig;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/** Exercise the actual UI and generated spec without loading application databases. */
@SpringBootTest(classes = SwaggerUiIntegrationTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SwaggerUiIntegrationTest {
    @LocalServerPort
    private int port;

    @Test
    void servesSwaggerUiAndApiDocsWithContextPath() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10)).build()) {
            String base = "http://localhost:" + port + "/list-project-backend";
            var ui = client.send(HttpRequest.newBuilder(URI.create(base + "/swagger-ui.html"))
                    .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, ui.statusCode());
            assertTrue(ui.body().contains("Swagger UI"));

            var spec = client.send(HttpRequest.newBuilder(URI.create(base + "/v3/api-docs"))
                    .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, spec.statusCode());
            assertTrue(spec.body().contains("\"openapi\""));
        }
    }

    @Test
    void apiDocsContainErrorCodesAndErrorResponse() throws Exception {
        JsonNode spec;
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            var response = client.send(HttpRequest.newBuilder(URI.create(
                            "http://localhost:" + port + "/list-project-backend/v3/api-docs"))
                    .timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
            spec = new ObjectMapper().readTree(response.body());
        }
        JsonNode schemas = spec.path("components").path("schemas");

        JsonNode errorCode = schemas.path("ErrorCode");
        assertEquals("string", errorCode.path("type").asString());
        assertEquals(ErrorCode.values().length, errorCode.path("enum").size());
        assertEquals("SPIDER_NOT_FOUND", errorCode.path("enum").get(ErrorCode.SPIDER_NOT_FOUND.ordinal()).asString());
        JsonNode jobConflict = errorCode.path("x-error-codes").path("SPIDER_JOB_ACTIVE");
        assertEquals(409, jobConflict.path("status").asInt());
        assertEquals("count", jobConflict.path("args").get(0).asString());
        assertEquals("jobs", jobConflict.path("args").get(1).asString());
        assertTrue(errorCode.path("description").asString().contains("| `CHALLENGE_REQUIRED` | 428 | host, url |"));

        JsonNode errorResponse = schemas.path("ErrorResponse");
        assertEquals("object", errorResponse.path("type").asString());
        assertEquals("#/components/schemas/ErrorCode",
                errorResponse.path("properties").path("code").path("$ref").asString());

        assertEquals("#/components/responses/ErrorResponse", spec.path("paths").path("/api/openapi-test")
                .path("get").path("responses").path("4XX").path("$ref").asString());
        assertTrue(spec.path("components").path("responses").path("ErrorResponse").path("content")
                .has("application/problem+json"));
    }

    @RestController
    static class OpenApiTestController {
        @GetMapping("/api/openapi-test")
        public String get() {
            return "ok";
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(excludeName = {
            "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
            "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
            "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
    })
    @Import({OpenApiErrorCodeConfig.class, OpenApiTestController.class})
    static class TestApplication {
    }
}
