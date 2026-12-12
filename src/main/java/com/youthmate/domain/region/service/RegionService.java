package com.youthmate.domain.region.service;

import com.youthmate.domain.region.dto.RegionFilter;
import com.youthmate.domain.region.dto.RegionName;
import com.youthmate.domain.region.dto.RegionResponse;
import com.youthmate.domain.region.entity.Region;
import com.youthmate.domain.region.enums.RegionLevel;
import com.youthmate.domain.region.repository.RegionRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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

    public Map<String, Long> findAllIdsByCode() {
        return regionRepository.findAll().stream()
                .collect(Collectors.toMap(Region::getCode, Region::getId));
    }

    // "경기도", "경기도 고양시" 같은 전체 이름 → 코드(정부24 소관기관명 대조용)
    public Map<String, String> findCodesByFullName() {
        return regionRepository.findAll().stream()
                .collect(Collectors.toMap(r -> r.getLevel() == RegionLevel.SIGUNGU
                        ? r.getParent().getName() + " " + r.getName() : r.getName(), Region::getCode));
    }

    public List<RegionName> findAllNames() {
        return regionRepository.findAll().stream()
                .map(r -> new RegionName(r.getCode(), r.getName(),
                        r.getLevel() == RegionLevel.SIGUNGU ? r.getParent().getName() : null))
                .toList();
    }

    public Long getSigunguId(String code) {
        return regionRepository.findByCode(code)
                .filter(region -> region.getLevel() == RegionLevel.SIGUNGU)
                .map(Region::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_REGION));
    }

    // 시군구: 자신과 상위 시도 대상 정책이 해당. 시도: 시도 자체나 그 아래 시군구 대상 정책이 해당
    public RegionFilter resolveFilter(String code) {
        Region region = regionRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(ErrorCode.REGION_NOT_FOUND));
        if (region.getLevel() == RegionLevel.SIGUNGU) {
            List<Long> ids = List.of(region.getId(), region.getParent().getId());
            return new RegionFilter(ids, ids);
        }
        List<Long> matchIds = Stream.concat(Stream.of(region.getId()),
                regionRepository.findByParentOrderByCode(region).stream().map(Region::getId)).toList();
        return new RegionFilter(matchIds, List.of(region.getId()));
    }
}
