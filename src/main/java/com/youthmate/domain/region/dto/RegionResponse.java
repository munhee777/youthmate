package com.youthmate.domain.region.dto;

import com.youthmate.domain.region.entity.Region;

public record RegionResponse(String code, String name) {

    public static RegionResponse from(Region region) {
        return new RegionResponse(region.getCode(), region.getName());
    }
}
