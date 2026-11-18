package com.youthmate.domain.region.repository;

import com.youthmate.domain.region.entity.Region;
import com.youthmate.domain.region.enums.RegionLevel;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionRepository extends JpaRepository<Region, Long> {

    List<Region> findByLevelOrderByCode(RegionLevel level);

    List<Region> findByParentOrderByCode(Region parent);

    Optional<Region> findByCode(String code);
}
