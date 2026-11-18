package com.youthmate.domain.region.dto;

import java.util.List;

public record RegionFilter(List<Long> matchIds, List<Long> excludeIds) {
}
