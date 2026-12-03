package com.lsb.listProjectBackend.mapper.schedule;

import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskLogTO;
import com.lsb.listProjectBackend.domain.schedule.LocalScheduledTaskTO;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTask;
import com.lsb.listProjectBackend.entity.local.schedule.LocalScheduledTaskLog;
import com.lsb.listProjectBackend.mapper.SpringAndIgnoreUnmappedMapperConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mapper(config = SpringAndIgnoreUnmappedMapperConfig.class)
public interface LocalScheduledTaskMapper {

    ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Mapping(target = "params", source = "params", qualifiedByName = "paramsToJson")
    @Mapping(target = "enabled", source = "enabled", qualifiedByName = "booleanToInteger")
    @Mapping(target = "forceRunOnStartup", source = "forceRunOnStartup", qualifiedByName = "booleanToIntegerDefaultFalse")
    LocalScheduledTask toEntity(LocalScheduledTaskTO to);

    /** nextRunTime 不在 DB，由 service 另外計算。 */
    @Mapping(target = "params", source = "params", qualifiedByName = "jsonToParams")
    @Mapping(target = "enabled", source = "enabled", qualifiedByName = "integerToBoolean")
    @Mapping(target = "forceRunOnStartup", source = "forceRunOnStartup", qualifiedByName = "integerToBooleanDefaultFalse")
    @Mapping(target = "nextRunTime", ignore = true)
    LocalScheduledTaskTO toDomain(LocalScheduledTask entity);

    List<LocalScheduledTaskTO> toDomainList(List<LocalScheduledTask> entity);

    LocalScheduledTaskLogTO toLogDomain(LocalScheduledTaskLog entity);

    List<LocalScheduledTaskLogTO> toLogDomainList(List<LocalScheduledTaskLog> entity);

    @Named("paramsToJson")
    default String paramsToJson(Map<String, Object> params) {
        return params == null || params.isEmpty() ? null : OBJECT_MAPPER.writeValueAsString(params);
    }

    @Named("jsonToParams")
    default Map<String, Object> jsonToParams(String json) {
        if (json == null || json.isBlank()) {
            return new LinkedHashMap<>();
        }
        return OBJECT_MAPPER.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
        });
    }

    @Named("booleanToInteger")
    default Integer booleanToInteger(Boolean value) {
        return Boolean.FALSE.equals(value) ? 0 : 1;
    }

    @Named("integerToBoolean")
    default Boolean integerToBoolean(Integer value) {
        return value == null || value != 0;
    }

    @Named("booleanToIntegerDefaultFalse")
    default Integer booleanToIntegerDefaultFalse(Boolean value) {
        return Boolean.TRUE.equals(value) ? 1 : 0;
    }

    @Named("integerToBooleanDefaultFalse")
    default Boolean integerToBooleanDefaultFalse(Integer value) {
        return value != null && value != 0;
    }
}
