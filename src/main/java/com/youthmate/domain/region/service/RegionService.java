package com.youthmate.domain.region.service;

import com.youthmate.domain.region.dto.RegionResponse;
import com.youthmate.domain.region.entity.Region;
import com.youthmate.domain.region.enums.RegionLevel;
import com.youthmate.domain.region.repository.RegionRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RegionService {

    private final RegionRepository regionRepository;

    public List<RegionResponse> findSidoList() {
        return regionRepository.findByLevelOrderByCode(RegionLevel.SIDO).stream()
                .map(RegionResponse::from)
                .toList();
    }

    public List<RegionResponse> findChildren(String sidoCode) {
        Region sido = regionRepository.findByCode(sidoCode)
                .filter(region -> region.getLevel() == RegionLevel.SIDO)
                .orElseThrow(() -> new BusinessException(ErrorCode.REGION_NOT_FOUND));
        return regionRepository.findByParentOrderByCode(sido).stream()
                .map(RegionResponse::from)
                .toList();
    }

    public Long getSigunguId(String code) {
        return regionRepository.findByCode(code)
                .filter(region -> region.getLevel() == RegionLevel.SIGUNGU)
                .map(Region::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REGION));
    }
}
