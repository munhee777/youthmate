package com.youthmate.domain.policy.service;

import com.youthmate.domain.policy.dto.CategoryCountResponse;
import com.youthmate.domain.policy.dto.PolicyDetailResponse;
import com.youthmate.domain.policy.dto.PolicyDetailResponse.RuleCondition;
import com.youthmate.domain.policy.dto.PolicyDetailResponse.RuleGroup;
import com.youthmate.domain.policy.dto.PolicyDetailResponse.RuleNode;
import com.youthmate.domain.policy.dto.PolicyDetailRow;
import com.youthmate.domain.policy.dto.PolicyPageResponse;
import com.youthmate.domain.policy.dto.PolicyQueryRows.ConditionRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.ConditionValueRow;
import com.youthmate.domain.policy.dto.PolicyQueryRows.GroupRow;
import com.youthmate.domain.policy.dto.PolicySearchCondition;
import com.youthmate.domain.policy.dto.PolicySummaryResponse;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.PolicyCategory;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import com.youthmate.domain.region.dto.RegionFilter;
import com.youthmate.domain.region.service.RegionService;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PolicyQueryService {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final PolicyQueryMapper policyQueryMapper;
    private final RegionService regionService;

    public PolicyPageResponse search(String keyword, String regionCode, List<ApplicationStatus> statuses,
                                     List<PolicyCategory> categories, int page, int size) {
        RegionFilter region = regionCode == null || regionCode.isBlank() ? null : regionService.resolveFilter(regionCode);
        PolicySearchCondition condition = new PolicySearchCondition(
                keyword,
                region == null ? null : region.matchIds(),
                region == null ? null : region.excludeIds(),
                statuses,
                categories,
                today(),
                size,
                (long) page * size,
                null,
                null);
        List<PolicySummaryResponse> items = policyQueryMapper.findPolicies(condition).stream()
                .map(PolicySummaryResponse::from)
                .toList();
        return new PolicyPageResponse(items, page, size, policyQueryMapper.countPolicies(condition));
    }

    public PolicyDetailResponse getDetail(long policyId) {
        PolicyDetailRow row = policyQueryMapper.findDetail(policyId, today())
                .orElseThrow(() -> new BusinessException(ErrorCode.POLICY_NOT_FOUND));
        long versionId = row.versionId();
        return new PolicyDetailResponse(
                row.id(), row.versionNo(), row.title(), row.description(), row.supportContent(), row.agencyName(),
                policyQueryMapper.findCategories(policyId).stream().sorted().toList(),
                row.regionScopeType(), policyQueryMapper.findRegions(versionId),
                row.applicationPeriodType(), row.applicationStatus(),
                row.applicationStartDate(), row.applicationEndDate(), row.businessEndDate(),
                row.applicationMethod(), row.applicationUrl(), row.siteUrl(), row.noticeUrl(),
                policyQueryMapper.findSources(versionId),
                buildRuleTree(versionId));
    }

    // 선언 순서대로, 정책이 없는 분류도 0으로 채운다
    public List<CategoryCountResponse> countByCategory() {
        Map<PolicyCategory, CategoryCountResponse> counts = policyQueryMapper.countByCategory(today()).stream()
                .collect(Collectors.toMap(CategoryCountResponse::category, Function.identity()));
        return Arrays.stream(PolicyCategory.values())
                .map(c -> counts.getOrDefault(c, new CategoryCountResponse(c, 0, 0)))
                .toList();
    }

    private RuleGroup buildRuleTree(long versionId) {
        List<GroupRow> groups = policyQueryMapper.findGroups(versionId);
        Map<Long, List<ConditionRow>> conditionsByGroup = policyQueryMapper.findConditions(versionId).stream()
                .collect(Collectors.groupingBy(ConditionRow::groupId));
        Map<Long, List<String>> valuesByCondition = policyQueryMapper.findConditionValues(versionId).stream()
                .collect(Collectors.groupingBy(ConditionValueRow::conditionId,
                        Collectors.mapping(ConditionValueRow::valueCode, Collectors.toList())));
        return groups.stream()
                .filter(g -> g.parentGroupId() == null)
                .findFirst()
                .map(root -> toGroup(root, groups, conditionsByGroup, valuesByCondition))
                .orElse(null);
    }

    private RuleGroup toGroup(GroupRow group, List<GroupRow> groups, Map<Long, List<ConditionRow>> conditionsByGroup,
                              Map<Long, List<String>> valuesByCondition) {
        record Ordered(int sortOrder, RuleNode node) {
        }
        List<Ordered> items = new ArrayList<>();
        for (ConditionRow c : conditionsByGroup.getOrDefault(group.id(), List.of())) {
            items.add(new Ordered(c.sortOrder(), new RuleCondition("CONDITION", c.id(), c.attributeCode(),
                    c.comparisonOperator(), c.valueNumber(), c.valueNumberUpper(),
                    valuesByCondition.getOrDefault(c.id(), List.of()), c.referenceDateRule(), c.referenceDate(),
                    c.sourceExcerpt(), c.manualReviewRequired())));
        }
        for (GroupRow child : groups) {
            if (group.id().equals(child.parentGroupId())) {
                items.add(new Ordered(child.sortOrder(), toGroup(child, groups, conditionsByGroup, valuesByCondition)));
            }
        }
        items.sort(Comparator.comparingInt(Ordered::sortOrder));
        return new RuleGroup(group.logicalOperator(), items.stream().map(Ordered::node).toList());
    }

    private static LocalDate today() {
        return LocalDate.now(KOREA);
    }
}
