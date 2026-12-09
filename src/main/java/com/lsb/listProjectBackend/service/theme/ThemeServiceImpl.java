package com.lsb.listProjectBackend.service.theme;

import com.lsb.listProjectBackend.aop.UseDynamic;
import com.lsb.listProjectBackend.aop.UseDynamicTx;
import com.lsb.listProjectBackend.domain.common.ErrorCode;
import com.lsb.listProjectBackend.domain.common.LsbException;
import com.lsb.listProjectBackend.domain.theme.*;
import com.lsb.listProjectBackend.entity.dynamic.share.ShareTagMap;
import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeCustomValue;
import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeHeader;
import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeTag;
import com.lsb.listProjectBackend.entity.dynamic.theme.ThemeTopCustomValue;
import com.lsb.listProjectBackend.mapper.theme.ThemeMapper;
import com.lsb.listProjectBackend.repository.dynamic.share.ShareTagMapRepository;
import com.lsb.listProjectBackend.repository.dynamic.theme.ThemeCustomValueRepository;
import com.lsb.listProjectBackend.repository.dynamic.theme.ThemeHeaderRepository;
import com.lsb.listProjectBackend.repository.dynamic.theme.ThemeTopCustomValueRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.*;
import java.util.stream.Collectors;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;

@Slf4j
@UseDynamic
@Service
@RequiredArgsConstructor
public class ThemeServiceImpl implements ThemeService {
    private final ThemeHeaderRepository themeHeaderRepository;
    private final ThemeCustomValueRepository themeCustomValueRepository;
    private final ThemeTopCustomValueRepository themeTopCustomValueRepository;
    private final ShareTagMapRepository shareTagMapRepository;
    private final ThemeItemService themeItemService;
    private final ThemeHiddenService themeHiddenService;

    private final ThemeMapper themeMapper;

    public List<ThemeHeaderTO> getAllTheme() {
        return themeMapper.headerToDomainList(themeHeaderRepository.findAll());
    }

    public ThemeHeaderTO getByHeaderId(String headerId) {
        Optional<ThemeHeader> themeHeader = themeHeaderRepository.findById(headerId);

        return themeMapper.headerToDomain(themeHeader.orElse(null));
    }

    public ThemeHeaderTO findTheme(ThemeHeaderTO headerTO) {
        ThemeHeader themeHeader = themeMapper.headerToEntity(headerTO);

        return themeMapper.headerToDomain(themeHeaderRepository.findById(themeHeader.getId()).orElse(null));
    }

    public boolean existTheme(ThemeHeaderTO headerTO) {
        ThemeHeader header = themeMapper.headerToEntity(headerTO);
        return themeHeaderRepository.existsById(header.getId());
    }

    @UseDynamicTx
    public void updateTheme(@RequestBody ThemeHeaderTO theme) {
        ThemeHeader themeHeader = themeMapper.headerToEntity(theme);
        String headerId = themeHeader.getId();
        themeHeader.setHeaderId(headerId);
        themeHeader.setUpdateTime(new Date().getTime());
        // save 以 merge 覆蓋整筆；同一交易內先 deleteById 再 save 同 id 會被 Hibernate 拒絕
        themeHeaderRepository.save(themeHeader);
        ThemeHeaderTO latest = getByHeaderId(headerId);
        syncShareTagMappings(headerId, latest == null ? null : latest.themeTagList());
    }

    /**
     * 刪除主題及只屬於該主題的設定與對應；共用資料（theme_item、share_tag、share_tag_value）不刪。
     */
    @UseDynamicTx
    public void deleteTheme(ThemeHeaderTO headerTO) {
        ThemeHeader header = themeMapper.headerToEntity(headerTO);
        String headerId = header.getId();
        Optional<ThemeHeader> themeHeaderOptional = themeHeaderRepository.findById(headerId);
        if (themeHeaderOptional.isPresent()) {
            themeHeaderRepository.deleteById(headerId);
            themeItemService.deleteThemeItemMapByHeaderId(headerId);
            themeCustomValueRepository.deleteByHeaderId(headerId);
            themeTopCustomValueRepository.deleteByHeaderId(headerId);
            shareTagMapRepository.deleteByThemeHeaderId(headerId);
            themeHiddenService.delete(headerId);
        } else {
            throw new LsbException(ErrorCode.THEME_NOT_FOUND, "headerId", headerId);
        }
    }

    @UseDynamicTx
    public void copyTheme(CopyThemeReqTO request) {
        ThemeHeader source = themeMapper.headerToEntity(request.source());
        ThemeHeader target = themeMapper.headerToEntity(request.target());
        Optional<ThemeHeader> sourceOptional = themeHeaderRepository.findById(source.getId());
        boolean existTarget = themeHeaderRepository.existsById(target.getId());
        if (sourceOptional.isEmpty()) {
            throw new LsbException(ErrorCode.THEME_NOT_FOUND, "headerId", source.getId());
        }
        if (existTarget) {
            throw new LsbException(ErrorCode.THEME_ALREADY_EXISTS, "headerId", target.getId());
        }
        String headerId = target.getId();
        target.setHeaderId(headerId);
        target.setUpdateTime(new Date().getTime());
        themeHeaderRepository.save(target);
        themeItemService.copyMapping(source.getId(), headerId);
        ThemeHeaderTO sourceTheme = themeMapper.headerToDomain(sourceOptional.get());
        syncShareTagMappings(headerId, sourceTheme.themeTagList());
    }

    public Map<String, Map<String, String>> findCustomValue(ThemeCustomValueReqTO request) {
        List<ThemeCustomValue> list = themeCustomValueRepository.findByHeaderIdAndInCorrDataValue(request.headerId(),
                request.valueList());
        // 先用data來groupBy,toMap成自定義的byKey跟value
        return list.stream().collect(
                groupingBy(ThemeCustomValue::getCorrespondDataValue,
                        toMap(ThemeCustomValue::getByKey, ThemeCustomValue::getCustomValue)));

    }

    public void updateCustomValue(ThemeCustomValueTO customValueTO) {
        themeCustomValueRepository.save(themeMapper.customValueToEntity(customValueTO));
    }

    public Map<String, String> findTopCustomValue(String headerId) {
        List<ThemeTopCustomValue> list = themeTopCustomValueRepository.findByHeaderId(headerId);
        // 先用data來groupBy,toMap成自定義的byKey跟value
        return list.stream().collect(
                Collectors.toMap(ThemeTopCustomValue::getByKey, ThemeTopCustomValue::getCustomValue));
    }

    public void updateTopCustomValue(ThemeTopCustomValueTO topCustomValueTO) {
        themeTopCustomValueRepository.save(themeMapper.topCustomValueToEntity(topCustomValueTO));
    }

    private void syncShareTagMappings(String headerId, List<ThemeTag> themeTagList) {
        List<ShareTagMap> existingMappings = shareTagMapRepository.findByThemeHeaderId(headerId);
        Set<String> desiredShareTagIds = themeTagList == null
                ? Collections.emptySet()
                : themeTagList.stream()
                        .map(ThemeTag::getShareTagId)
                        .filter(StringUtils::hasText)
                        .collect(Collectors.toSet());

        Set<String> currentShareTagIds = existingMappings.stream()
                .map(ShareTagMap::getShareTagId)
                .collect(Collectors.toSet());

        List<ShareTagMap> toRemove = existingMappings.stream()
                .filter(mapping -> !desiredShareTagIds.contains(mapping.getShareTagId()))
                .collect(Collectors.toList());
        if (!toRemove.isEmpty()) {
            shareTagMapRepository.deleteAll(toRemove);
        }

        List<ShareTagMap> toAdd = desiredShareTagIds.stream()
                .filter(shareTagId -> !currentShareTagIds.contains(shareTagId))
                .map(shareTagId -> {
                    ShareTagMap shareTagMap = new ShareTagMap();
                    shareTagMap.setShareTagId(shareTagId);
                    shareTagMap.setThemeHeaderId(headerId);
                    return shareTagMap;
                })
                .collect(Collectors.toList());
        if (!toAdd.isEmpty()) {
            shareTagMapRepository.saveAll(toAdd);
        }
    }
}
