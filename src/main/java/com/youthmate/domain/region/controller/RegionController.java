package com.youthmate.domain.region.controller;

import com.youthmate.domain.region.dto.RegionResponse;
import com.youthmate.domain.region.service.RegionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/regions")
@RequiredArgsConstructor
public class RegionController {

    private final RegionService regionService;

    @GetMapping
    public List<RegionResponse> sidoList() {
        return regionService.findSidoList();
    }

    @GetMapping("/{sidoCode}/children")
    public List<RegionResponse> children(@PathVariable String sidoCode) {
        return regionService.findChildren(sidoCode);
    }
}
