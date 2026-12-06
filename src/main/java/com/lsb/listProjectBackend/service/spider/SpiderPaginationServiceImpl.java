package com.lsb.listProjectBackend.service.spider;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationParamPreviewTO;
import com.lsb.listProjectBackend.domain.spider.SpiderPaginationTO;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPagination;
import com.lsb.listProjectBackend.entity.dynamic.spider.SpiderPaginationConfig;
import com.lsb.listProjectBackend.mapper.spider.SpiderPaginationMapper;
import com.lsb.listProjectBackend.repository.dynamic.spider.SpiderPaginationRepository;
import com.lsb.listProjectBackend.utils.JsonUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Slf4j
@UseDynamic
@Service
@RequiredArgsConstructor
public class SpiderPaginationServiceImpl implements SpiderPaginationService {
    private final SpiderPaginationRepository spiderPaginationRepository;

    private final SpiderPaginationMapper spiderPaginationMapper;

    private final SpiderPaginationParameterService parameterService;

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
        List<Map<String, Object>> combinations;
        try {
            combinations = parameterService.expand(config.getParamSettings(), LocalDateTime.now());
        } catch (IllegalArgumentException e) {
            throw new LsbException(e.getMessage(), e);
        }
        return combinations.stream()
                .map(params -> new SpiderPaginationParamPreviewTO(params,
                        JsonUtils.replaceValueByJsonPath(config.getGroupIdTemplate(), params),
                        JsonUtils.replaceValueByJsonPath(config.getStartUrl(), params)))
                .toList();
    }
}
