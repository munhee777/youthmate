package com.youthmate.domain.region.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import com.youthmate.domain.region.dto.RegionResponse;
import com.youthmate.domain.region.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "지역", description = "시도·시군구 목록")
@SecurityRequirements
@RestController
@RequestMapping("/api/regions")
@RequiredArgsConstructor
public class RegionController {

    private final RegionService regionService;

    @Operation(summary = "시도 목록")
    @GetMapping
    public List<RegionResponse> sidoList() {
        return regionService.findSidoList();
    }

    @Operation(summary = "하위 지역 목록", description = "시도 코드의 시군구 목록을 돌려준다.")
    @GetMapping("/{sidoCode}/children")
    public List<RegionResponse> children(@PathVariable String sidoCode) {
        return regionService.findChildren(sidoCode);
    }
}
