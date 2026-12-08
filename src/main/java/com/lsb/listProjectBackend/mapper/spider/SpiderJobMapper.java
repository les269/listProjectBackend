package com.lsb.listProjectBackend.mapper.spider;

import com.lsb.listProjectBackend.domain.spider.SpiderJobTO;
import com.lsb.listProjectBackend.entity.local.spider.SpiderJob;
import com.lsb.listProjectBackend.mapper.SpringAndIgnoreUnmappedMapperConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mapper(config = SpringAndIgnoreUnmappedMapperConfig.class)
public interface SpiderJobMapper {

    ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    /** instanceKey 由 service 填入。 */
    @Mapping(target = "lockKeys", source = "lockKeys", qualifiedByName = "lockKeysToJson")
    @Mapping(target = "params", source = "params", qualifiedByName = "paramsToJson")
    @Mapping(target = "instanceKey", ignore = true)
    SpiderJob toEntity(SpiderJobTO to);

    @Mapping(target = "lockKeys", source = "lockKeys", qualifiedByName = "jsonToLockKeys")
    @Mapping(target = "params", source = "params", qualifiedByName = "jsonToParams")
    SpiderJobTO toDomain(SpiderJob entity);

    List<SpiderJobTO> toDomainList(List<SpiderJob> entity);

    @Named("lockKeysToJson")
    default String lockKeysToJson(List<String> lockKeys) {
        return OBJECT_MAPPER.writeValueAsString(lockKeys == null ? List.of() : lockKeys);
    }

    @Named("jsonToLockKeys")
    default List<String> jsonToLockKeys(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        return OBJECT_MAPPER.readValue(json, new TypeReference<ArrayList<String>>() {
        });
    }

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
}
