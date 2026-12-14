package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationDataTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationParamPreviewTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPagination;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;
import com.lsb.listProjectBackend.mapper.spider.SpiderPaginationMapper;
import com.lsb.listProjectBackend.repository.dynamic.spider.SpiderPaginationRepository;
import com.lsb.listProjectBackend.service.common.SettingService;
import com.lsb.listProjectBackend.utils.JsonUtils;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@UseDynamic
@Service
@RequiredArgsConstructor
public class SpiderPaginationServiceImpl implements SpiderPaginationService {
    private final SpiderPaginationRepository spiderPaginationRepository;

    private final SpiderPaginationMapper spiderPaginationMapper;

    private final SpiderPaginationParameterService spiderPaginationParameterService;

    private final SpiderPaginationDataService spiderPaginationDataService;

    private final SpiderPaginationUpdatePolicy spiderPaginationUpdatePolicy;

    private final SettingService settingService;

    @Override
    public List<SpiderPaginationTO> getAll() {
        return spiderPaginationMapper.toDomainList(spiderPaginationRepository.findAll());
    }

    @Override
    public SpiderPaginationTO getById(String spiderPaginationId) {
        return spiderPaginationMapper.toDomain(spiderPaginationRepository.findById(spiderPaginationId).orElse(null));
    }

    @Override
    public void update(SpiderPaginationTO req) {
        SpiderPagination entity = spiderPaginationMapper.toEntity(req);
        if (entity.getPaginationConfig() == null) {
            entity.setPaginationConfig(new SpiderPaginationConfig());
        }
        spiderPaginationRepository.save(entity);
    }

    @Override
    public void delete(String spiderPaginationId) {
        spiderPaginationRepository.deleteById(spiderPaginationId);
    }

    @Override
    public boolean exists(String spiderPaginationId) {
        return spiderPaginationRepository.existsById(spiderPaginationId);
    }

    @Override
    public List<SpiderPaginationParamPreviewTO> previewParams(SpiderPaginationTO req) {
        SpiderPaginationConfig config = req == null || req.paginationConfig() == null
                ? new SpiderPaginationConfig()
                : req.paginationConfig();
        ZonedDateTime now = ZonedDateTime.now(settingService.getSystemTimeZone().toZoneId());
        try {
            List<Map<String, Object>> combinations = spiderPaginationParameterService.expand(
                    config.getParamSettings(), now.toLocalDateTime());
            // 未儲存的新設定沒有既有資料，全部視為新群組
            Map<String, List<SpiderPaginationDataTO>> existing = req == null || Utils.isBlank(req.spiderPaginationId())
                    ? Map.of()
                    : spiderPaginationDataService.getBySpiderPaginationId(req.spiderPaginationId()).stream()
                            .collect(Collectors.groupingBy(SpiderPaginationDataTO::groupId));
            return combinations.stream().map(params -> {
                String groupId = JsonUtils.replaceValueByJsonPath(config.getGroupIdTemplate(), params);
                Instant lastSuccessTime = spiderPaginationUpdatePolicy.groupLastSuccessTime(
                        existing.getOrDefault(groupId, List.of()));
                return new SpiderPaginationParamPreviewTO(params, groupId,
                        JsonUtils.replaceValueByJsonPath(config.getStartUrl(), params), lastSuccessTime,
                        spiderPaginationUpdatePolicy.shouldUpdate(lastSuccessTime, config, params, now, false),
                        spiderPaginationUpdatePolicy.nextUpdateTime(lastSuccessTime, config, params, now));
            }).toList();
        } catch (IllegalArgumentException e) {
            throw new LsbException(ErrorCode.INVALID_ARGUMENT, Collections.singletonMap("detail", e.getMessage()), e);
        }
    }
}
