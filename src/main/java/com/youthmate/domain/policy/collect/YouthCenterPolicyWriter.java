package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.collect.PolicySnapshot.RuleCondition;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleGroup;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleNode;
import com.youthmate.domain.policy.entity.EligibilityRuleGroup;
import com.youthmate.domain.policy.entity.Policy;
import com.youthmate.domain.policy.entity.PolicyChecklistItem;
import com.youthmate.domain.policy.entity.PolicySource;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.repository.PolicyRepository;
import com.youthmate.domain.policy.repository.PolicySourceRepository;
import com.youthmate.domain.policy.repository.PolicyVersionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 정책 한 건씩 별도 트랜잭션으로 저장해 한 건의 실패가 나머지를 막지 않게 한다
@Component
@RequiredArgsConstructor
public class YouthCenterPolicyWriter {

    public enum Outcome { CREATED, VERSIONED, UNCHANGED }

    private final YouthCenterPolicyMapper mapper;
    private final PolicyRepository policyRepository;
    private final PolicySourceRepository sourceRepository;
    private final PolicyVersionRepository versionRepository;

    @Transactional
    public Outcome upsert(YouthCenterClient.Item item, Map<String, Long> regionIdsByCode, Instant now,
                          List<PolicyChecklistItem.Spec> aiDocuments) {
        PolicySnapshot snapshot = mapper.map(item.policy(), regionIdsByCode.keySet(), aiDocuments);
        String hash = snapshot.contentHash();
        PolicySource source = sourceRepository
                .findBySourceCodeAndExternalPolicyId(SourceCode.YOUTH_CENTER, snapshot.externalId())
                .orElse(null);

        // 버전이 출처를 참조하므로 새 정책은 출처를 먼저 저장한다
        if (source == null) {
            Policy policy = Policy.create();
            policy.changeCategories(snapshot.categories());
            policyRepository.save(policy);
            source = PolicySource.of(policy, SourceCode.YOUTH_CENTER, snapshot.externalId());
            source.recordFetch(snapshot.sourceUrl(), item.rawJson(), hash, snapshot.sourceModifiedAt(), now);
            sourceRepository.save(source);
            saveVersion(policy, 1, snapshot, regionIdsByCode, source);
            return Outcome.CREATED;
        }

        Policy policy = source.getPolicy();
        policy.restore();
        policy.changeCategories(snapshot.categories());
        Outcome outcome;
        if (hash.equals(source.getContentHash())) {
            outcome = Outcome.UNCHANGED;
        } else {
            saveVersion(policy, versionRepository.findLatestVersionNo(policy.getId()) + 1, snapshot,
                    regionIdsByCode, source);
            outcome = Outcome.VERSIONED;
        }
        source.recordFetch(snapshot.sourceUrl(), item.rawJson(), hash, snapshot.sourceModifiedAt(), now);
        sourceRepository.save(source);
        return outcome;
    }

    @Transactional
    public int archiveNotSeenSince(Instant before, Instant now) {
        var stale = sourceRepository.findNotSeenSince(SourceCode.YOUTH_CENTER, before);
        stale.forEach(source -> source.getPolicy().archive(now));
        return stale.size();
    }

    private void saveVersion(Policy policy, int versionNo, PolicySnapshot snapshot, Map<String, Long> regionIds,
                             PolicySource source) {
        PolicyVersion version = PolicyVersion.create(policy, versionNo, snapshot.content());
        version.addSource(source, true);
        snapshot.regionCodes().forEach(code -> version.addRegionTarget(regionIds.get(code)));
        addGroup(version, null, snapshot.rules(), 0);
        snapshot.checklist().forEach(version::addChecklistItem);
        versionRepository.save(version);
    }

    private void addGroup(PolicyVersion version, EligibilityRuleGroup parent, RuleGroup node, int sortOrder) {
        EligibilityRuleGroup group = version.addRuleGroup(parent, node.operator(), sortOrder);
        for (int i = 0; i < node.children().size(); i++) {
            RuleNode child = node.children().get(i);
            if (child instanceof RuleCondition condition) {
                group.addCondition(condition.spec(), i);
            } else {
                addGroup(version, group, (RuleGroup) child, i);
            }
        }
    }
}
