package com.lsb.listProjectBackend.config;

import com.lsb.listProjectBackend.domain.common.ErrorCode;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把錯誤回應格式與 {@link ErrorCode} 清單寫進 OpenAPI，新增或修改代碼後重啟即反映在 Swagger。
 * <p>
 * 產生：
 * <ul>
 * <li>{@code components.schemas.ErrorCode}：代碼 enum，description 為代碼表，
 * {@code x-error-codes} 為機器可讀的 status、args、defaultMessage</li>
 * <li>{@code components.schemas.ErrorResponse}：ProblemDetail 加上 code、args</li>
 * <li>每個 operation 的 {@code 4XX} 回應，引用 {@code components.responses.ErrorResponse}</li>
 * </ul>
 */
@Configuration
public class OpenApiErrorCodeConfig {
    static final String ERROR_CODE_SCHEMA = "ErrorCode";
    static final String ERROR_RESPONSE_SCHEMA = "ErrorResponse";
    static final String ERROR_RESPONSE = "ErrorResponse";
    static final String ERROR_CODES_EXTENSION = "x-error-codes";
    private static final String PROBLEM_JSON = "application/problem+json";

    @Bean
    public OpenApiCustomizer errorCodeOpenApiCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            Components components = openApi.getComponents();
            components.addSchemas(ERROR_CODE_SCHEMA, errorCodeSchema());
            components.addSchemas(ERROR_RESPONSE_SCHEMA, errorResponseSchema());
            components.addResponses(ERROR_RESPONSE, new ApiResponse()
                    .description("業務錯誤，依 code 查翻譯並代入 args；缺翻譯時顯示 detail")
                    .content(new Content().addMediaType(PROBLEM_JSON, new MediaType()
                            .schema(new Schema<>().$ref("#/components/schemas/" + ERROR_RESPONSE_SCHEMA)))));
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().values().forEach(pathItem -> pathItem.readOperations().forEach(operation -> {
                if (operation.getResponses() == null) {
                    operation.setResponses(new ApiResponses());
                }
                operation.getResponses().addApiResponse("4XX",
                        new ApiResponse().$ref("#/components/responses/" + ERROR_RESPONSE));
            }));
        };
    }

    private static Schema<String> errorCodeSchema() {
        StringBuilder description = new StringBuilder("""
                錯誤代碼。前端以代碼查翻譯檔，佔位符名稱與 args 欄位相同。

                | code | status | args | 預設訊息 |
                | --- | --- | --- | --- |
                """);
        List<String> names = new ArrayList<>();
        Map<String, Object> details = new LinkedHashMap<>();
        for (ErrorCode errorCode : ErrorCode.values()) {
            List<String> args = errorCode.getArgNames();
            names.add(errorCode.name());
            description.append("| `").append(errorCode.name()).append("` | ")
                    .append(errorCode.getStatus().value()).append(" | ")
                    .append(args.isEmpty() ? "—" : String.join(", ", args)).append(" | ")
                    .append(errorCode.getDefaultMessage()).append(" |\n");
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("status", errorCode.getStatus().value());
            detail.put("args", args);
            detail.put("defaultMessage", errorCode.getDefaultMessage());
            details.put(errorCode.name(), detail);
        }
        Schema<String> schema = new StringSchema();
        schema.setEnum(names);
        schema.setDescription(description.toString());
        schema.addExtension(ERROR_CODES_EXTENSION, details);
        return schema;
    }

    private static Schema<Object> errorResponseSchema() {
        Schema<Object> args = new ObjectSchema();
        args.setAdditionalProperties(true);
        args.setDescription("佔位符參數；值可能為 null，清單類參數為陣列");
        Schema<Object> schema = new ObjectSchema();
        schema.setDescription("RFC 9457 ProblemDetail，加上擴充欄位 code、args");
        schema.addProperty("type", new StringSchema().description("固定為 about:blank"));
        schema.addProperty("title", new StringSchema().description("HTTP 狀態的英文名稱"));
        schema.addProperty("status", new IntegerSchema().description("HTTP 狀態碼"));
        schema.addProperty("detail", new StringSchema().description("後端預設訊息（中文，參數已代入）"));
        schema.addProperty("instance", new StringSchema().description("請求路徑"));
        schema.addProperty("code", new Schema<>().$ref("#/components/schemas/" + ERROR_CODE_SCHEMA));
        schema.addProperty("args", args);
        schema.setRequired(List.of("status", "code", "args"));
        return schema;
    }
}
