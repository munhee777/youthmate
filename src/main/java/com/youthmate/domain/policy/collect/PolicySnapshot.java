package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.entity.EligibilityCondition;
import com.youthmate.domain.policy.entity.PolicyChecklistItem;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.LogicalOperator;
import com.youthmate.domain.policy.enums.PolicyCategory;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

public record PolicySnapshot(
        String externalId,
        String sourceUrl,
        Instant sourceModifiedAt,
        PolicyVersion.Content content,
        List<String> regionCodes,
        RuleGroup rules,
        List<PolicyChecklistItem.Spec> checklist,
        Set<PolicyCategory> categories) {

    public sealed interface RuleNode permits RuleGroup, RuleCondition {
    }

    public record RuleGroup(LogicalOperator operator, List<RuleNode> children) implements RuleNode {
    }

    public record RuleCondition(EligibilityCondition.Spec spec) implements RuleNode {
    }

    // 판단에 영향을 주는 값만 해시한다. 설명 문구만 바뀌면 새 버전을 만들지 않는다(14.1).
    // 분류(categories)는 정책 단위로 따로 맞추므로 넣지 않는다
    public String contentHash() {
        String key = String.join("\n",
                String.valueOf(content.regionScopeType()), String.valueOf(regionCodes),
                String.valueOf(content.applicationPeriodType()), String.valueOf(content.applicationStartDate()),
                String.valueOf(content.applicationEndDate()), String.valueOf(content.applicationMethod()),
                String.valueOf(content.applicationUrl()), String.valueOf(rules),
                String.valueOf(checklist.stream().map(PolicyChecklistItem.Spec::hashKey).toList()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
