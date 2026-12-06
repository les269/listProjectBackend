package com.lsb.listProjectBackend.mapper.common;

import com.lsb.listProjectBackend.domain.common.NotificationCreateTO;
import com.lsb.listProjectBackend.domain.common.NotificationTO;
import com.lsb.listProjectBackend.entity.dynamic.common.Notification;
import com.lsb.listProjectBackend.mapper.SpringAndIgnoreUnmappedMapperConfig;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = SpringAndIgnoreUnmappedMapperConfig.class)
public interface NotificationMapper {

    Notification toEntity(NotificationCreateTO to);

    NotificationTO toDomain(Notification entity);

    List<NotificationTO> toDomainList(List<Notification> list);
}
