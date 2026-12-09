package com.lsb.listProjectBackend.service.common;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.domain.common.HostCredentialTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTestReqTO;
import com.lsb.listProjectBackend.domain.common.HostCredentialTestResultTO;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.mapper.common.HostCredentialMapper;
import com.lsb.listProjectBackend.repository.dynamic.common.HostCredentialRepository;
import com.lsb.listProjectBackend.service.spider.SpiderExecutionService;
import com.lsb.listProjectBackend.utils.Utils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@UseDynamic
@Service
@RequiredArgsConstructor
public class HostCredentialServiceImpl implements HostCredentialService {
    private final HostCredentialRepository hostCredentialRepository;
    private final HostCredentialMapper hostCredentialMapper;
    private final SpiderExecutionService spiderExecutionService;

    @Override
    public List<HostCredentialTO> getAll() {
        return hostCredentialMapper.toDomainList(hostCredentialRepository.findAll());
    }

    @Override
    public HostCredentialTO getByHost(String host) {
        if (Utils.isBlank(host)) {
            return null;
        }
        return hostCredentialMapper.toDomain(
                hostCredentialRepository.findById(host.trim().toLowerCase(Locale.ROOT)).orElse(null));
    }

    @Override
    public Map<String, HostCredentialTO> getAllMap() {
        return getAll().stream().collect(Collectors.toMap(HostCredentialTO::host, Function.identity()));
    }

    @Override
    public void update(HostCredentialTO req) {
        if (req == null || Utils.isBlank(req.host())) {
            throw new LsbException(ErrorCode.HOST_REQUIRED);
        }
        hostCredentialRepository.save(hostCredentialMapper.toEntity(new HostCredentialTO(
                req.host().trim().toLowerCase(Locale.ROOT),
                req.headers() == null ? List.of() : req.headers(),
                req.cookies() == null ? List.of() : req.cookies(),
                null)));
    }

    @Override
    public void delete(String host) {
        if (Utils.isNotBlank(host)) {
            hostCredentialRepository.deleteById(host.trim().toLowerCase(Locale.ROOT));
        }
    }

    @Override
    public HostCredentialTestResultTO test(HostCredentialTestReqTO req) {
        if (req == null || Utils.getHost(req.url()) == null) {
            throw new LsbException(ErrorCode.URL_INVALID, "url", req == null ? null : req.url());
        }
        return spiderExecutionService.testRequest(req.url(), req.headers(), req.cookies());
    }
}
