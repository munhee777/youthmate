package com.youthmate.domain.policy.collect;

import com.youthmate.domain.policy.collect.PolicySnapshot.RuleCondition;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleGroup;
import com.youthmate.domain.policy.collect.PolicySnapshot.RuleNode;
import com.youthmate.domain.policy.collect.SourceConflicts.AgeRange;
import com.youthmate.domain.policy.entity.EligibilityRuleGroup;
import com.youthmate.domain.policy.entity.Policy;
import com.youthmate.domain.policy.entity.PolicySource;
import com.youthmate.domain.policy.entity.PolicyVersion;
import com.youthmate.domain.policy.enums.SourceCode;
import com.youthmate.domain.policy.repository.PolicyRepository;
import com.youthmate.domain.policy.repository.PolicySourceRepository;
import com.youthmate.domain.policy.repository.PolicyVersionRepository;
import java.time.Instant;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

// 정책 한 건씩 별도 트랜잭션으로 저장해 한 건의 실패가 나머지를 막지 않게 한다
@Component
@RequiredArgsConstructor
public class CollectedPolicyWriter {

    // LINKED: 다른 출처가 만든 정책에 추가 출처로만 붙어 있음(내용·버전은 주 출처가 정한다, 14.1)
    public enum Outcome { CREATED, VERSIONED, UNCHANGED, LINKED }

    private final PolicyRepository policyRepository;
    private final PolicySourceRepository sourceRepository;
    private final PolicyVersionRepository versionRepository;

    /** linkPolicyId: 처음 보는 출처를 새 정책 대신 붙일 기존 정책(없으면 null) */
    @Transactional
    public Outcome upsert(SourceCode sourceCode, PolicySnapshot snapshot, String rawJson,
                          Map<String, Long> regionIdsByCode, Instant now, Long linkPolicyId) {
        String hash = snapshot.contentHash();
        PolicySource source = sourceRepository
                .findBySourceCodeAndExternalPolicyId(sourceCode, snapshot.externalId())
                .orElse(null);

        if (source == null && linkPolicyId != null) {
            source = PolicySource.of(policyRepository.getReferenceById(linkPolicyId), sourceCode, snapshot.externalId());
            source.recordFetch(snapshot.sourceUrl(), rawJson, hash, snapshot.sourceModifiedAt(), now);
            compareWithPrimary(source, snapshot);
            sourceRepository.save(source);
            return Outcome.LINKED;
        }

        // 버전이 출처를 참조하므로 새 정책은 출처를 먼저 저장한다
        if (source == null) {
            Policy policy = Policy.create();
            policy.changeCategories(snapshot.categories());
            policyRepository.save(policy);
            source = PolicySource.of(policy, sourceCode, snapshot.externalId());
            source.recordFetch(snapshot.sourceUrl(), rawJson, hash, snapshot.sourceModifiedAt(), now);
            sourceRepository.save(source);
            saveVersion(policy, 1, snapshot, regionIdsByCode, source);
            return Outcome.CREATED;
        }

        // 추가 출처는 원본·해시와 주 출처 대비 충돌 표시만 갱신한다
        if (!sourceRepository.hasVersions(source)) {
            source.recordFetch(snapshot.sourceUrl(), rawJson, hash, snapshot.sourceModifiedAt(), now);
            compareWithPrimary(source, snapshot);
            return Outcome.LINKED;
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
        source.recordFetch(snapshot.sourceUrl(), rawJson, hash, snapshot.sourceModifiedAt(), now);
        sourceRepository.save(source);
        return outcome;
    }

    @Transactional
    public int archiveNotSeenSince(SourceCode sourceCode, Instant before, Instant now) {
        sourceRepository.clearConflictsNotSeenSince(sourceCode, before);
        var stale = sourceRepository.findNotSeenSince(sourceCode, before);
        stale.forEach(source -> source.getPolicy().archive(now));
        return stale.size();
    }

    private void compareWithPrimary(PolicySource source, PolicySnapshot snapshot) {
        PolicyVersion primary = versionRepository.findLatest(source.getPolicy().getId());
        AgeRange primaryAge = versionRepository.findAgeConditions(primary.getId()).stream()
                .map(c -> AgeRange.of(c.getComparisonOperator(), c.getValueNumber(), c.getValueNumberUpper()))
                .findFirst().orElse(null);
        source.markConflicts(SourceConflicts.ageDiffers(primaryAge, SourceConflicts.ageOf(snapshot.rules())),
                SourceConflicts.periodDiffers(primary, snapshot.content()));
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
