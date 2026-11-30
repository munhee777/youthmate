package com.youthmate.domain.eligibility.service;

import com.youthmate.domain.eligibility.dto.EligibilityRows.ConditionRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.GroupRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.TargetRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.ValueRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.VersionRow;
import com.youthmate.domain.eligibility.engine.PolicyRules;
import com.youthmate.domain.eligibility.engine.PolicyRules.Condition;
import com.youthmate.domain.eligibility.engine.PolicyRules.Group;
import com.youthmate.domain.eligibility.engine.PolicyRules.Node;
import com.youthmate.domain.eligibility.repository.EligibilityQueryMapper;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PolicyRulesLoader {

    private final EligibilityQueryMapper mapper;

    // 정책 수만큼 쿼리하지 않도록 버전 묶음 단위로 한 번에 읽는다.
    // 엔진은 신청자 지역 포함 여부만 보므로 대상 지역은 신청자 지역(regionIds)으로 걸러 읽는다
    Map<Long, PolicyRules> load(List<VersionRow> versions, Collection<Long> regionIds) {
        if (versions.isEmpty()) {
            return Map.of();
        }
        List<Long> versionIds = versions.stream().map(VersionRow::versionId).toList();
        Map<Long, Set<Long>> targets = mapper.findTargets(versionIds, regionIds).stream()
                .collect(Collectors.groupingBy(TargetRow::versionId,
                        Collectors.mapping(TargetRow::regionId, Collectors.toSet())));
        Map<Long, List<GroupRow>> groupsByVersion = mapper.findGroups(versionIds).stream()
                .collect(Collectors.groupingBy(GroupRow::versionId));
        Map<Long, List<ConditionRow>> conditionsByGroup = mapper.findConditions(versionIds).stream()
                .collect(Collectors.groupingBy(ConditionRow::groupId));
        Map<Long, Set<String>> valuesByCondition = mapper.findValues(versionIds).stream()
                .collect(Collectors.groupingBy(ValueRow::conditionId,
                        Collectors.mapping(ValueRow::valueCode, Collectors.toSet())));

        Map<Long, PolicyRules> result = new HashMap<>();
        for (VersionRow version : versions) {
            List<GroupRow> groups = groupsByVersion.getOrDefault(version.versionId(), List.of());
            Group root = groups.stream()
                    .filter(g -> g.parentGroupId() == null)
                    .findFirst()
                    .map(g -> toGroup(g, groups, conditionsByGroup, valuesByCondition))
                    .orElse(null);
            result.put(version.versionId(), new PolicyRules(version.regionScopeType(),
                    targets.getOrDefault(version.versionId(), Set.of()),
                    version.applicationStartDate(), version.applicationEndDate(), root, version.ageConflict()));
        }
        return result;
    }

    private Group toGroup(GroupRow group, List<GroupRow> groups, Map<Long, List<ConditionRow>> conditionsByGroup,
                          Map<Long, Set<String>> valuesByCondition) {
        record Ordered(int sortOrder, Node node) {
        }
        List<Ordered> children = new ArrayList<>();
        for (ConditionRow c : conditionsByGroup.getOrDefault(group.id(), List.of())) {
            children.add(new Ordered(c.sortOrder(), new Condition(c.id(), c.attributeCode(), c.comparisonOperator(),
                    c.valueNumber(), c.valueNumberUpper(), valuesByCondition.getOrDefault(c.id(), Set.of()),
                    c.referenceDateRule(), c.referenceDate(), c.manualReviewRequired())));
        }
        for (GroupRow child : groups) {
            if (Long.valueOf(group.id()).equals(child.parentGroupId())) {
                children.add(new Ordered(child.sortOrder(), toGroup(child, groups, conditionsByGroup, valuesByCondition)));
            }
        }
        children.sort(Comparator.comparingInt(Ordered::sortOrder));
        return new Group(group.logicalOperator(), children.stream().map(Ordered::node).toList());
    }
}
