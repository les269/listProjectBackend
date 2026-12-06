package com.lsb.listProjectBackend.mapper.common;

import com.lsb.listProjectBackend.domain.common.HostCredentialTO;
import com.lsb.listProjectBackend.entity.dynamic.common.HostCredential;
import com.lsb.listProjectBackend.mapper.SpringAndIgnoreUnmappedMapperConfig;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = SpringAndIgnoreUnmappedMapperConfig.class)
public interface HostCredentialMapper {

    HostCredential toEntity(HostCredentialTO to);

    HostCredentialTO toDomain(HostCredential entity);

    List<HostCredentialTO> toDomainList(List<HostCredential> list);
}
