package com.youthmate.domain.eligibility.service;

import com.youthmate.domain.eligibility.dto.EligibilityPageResponse;
import com.youthmate.domain.eligibility.dto.EligibilityResponse;
import com.youthmate.domain.eligibility.dto.EligibilityRows.ApplicantRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.VersionRow;
import com.youthmate.domain.eligibility.dto.EligibilitySummary;
import com.youthmate.domain.eligibility.engine.Applicant;
import com.youthmate.domain.eligibility.engine.Applicant.Answer;
import com.youthmate.domain.eligibility.engine.EligibilityEngine;
import com.youthmate.domain.eligibility.engine.EligibilityResult;
import com.youthmate.domain.eligibility.engine.PolicyRules;
import com.youthmate.domain.eligibility.entity.EligibilityAssessment;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.repository.EligibilityAssessmentRepository;
import com.youthmate.domain.eligibility.repository.EligibilityQueryMapper;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EligibilityService {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final List<AssessmentStatus> RESULT_ORDER =
            List.of(AssessmentStatus.ELIGIBLE, AssessmentStatus.NEEDS_REVIEW, AssessmentStatus.INELIGIBLE);
    private static final List<ApplicationStatus> STATUS_ORDER =
            List.of(ApplicationStatus.OPEN, ApplicationStatus.UPCOMING, ApplicationStatus.TO_BE_ANNOUNCED,
                    ApplicationStatus.CLOSED);

    private final EligibilityQueryMapper mapper;
    private final PolicyRulesLoader rulesLoader;
    private final EligibilityAssessmentRepository assessmentRepository;

    // 나이·모집 기간이 날짜에 따라 바뀌므로 매번 계산하고, 같은 (사용자, 버전, revision) 행은 갱신해 이력으로 남긴다
    @Transactional
    public EligibilityResponse assess(long userId, long policyId) {
        LocalDate today = LocalDate.now(KOREA);
        ApplicantRow applicantRow = findApplicant(userId);
        VersionRow version = mapper.findCurrentVersions(policyId, today).stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.POLICY_NOT_FOUND));
        PolicyRules rules = rulesLoader.load(List.of(version), regionIds(applicantRow)).get(version.versionId());
        EligibilityResult result = EligibilityEngine.evaluate(toApplicant(applicantRow), rules, today);

        EligibilityAssessment assessment = assessmentRepository
                .findByUserIdAndPolicyVersionIdAndProfileRevision(userId, version.versionId(), applicantRow.profileRevision())
                .orElseGet(() -> EligibilityAssessment.create(userId, version.versionId(), applicantRow.profileRevision()));
        assessment.record(result.status(), result.conditions(), Instant.now());
        assessmentRepository.save(assessment);

        return new EligibilityResponse(policyId, version.title(), result.status(),
                new EligibilityResponse.Outcome(result.region().result(), result.region().reason()),
                result.rulesReason(),
                result.conditions().stream()
                        .map(c -> new EligibilityResponse.ConditionOutcome(c.conditionId(), c.result(), c.reason()))
                        .toList(),
                applicantRow.profileRevision(), assessment.getEvaluatedAt());
    }

    @Transactional(readOnly = true)
    public EligibilityPageResponse list(long userId, List<AssessmentStatus> resultFilter, int page, int size) {
        LocalDate today = LocalDate.now(KOREA);
        ApplicantRow applicantRow = findApplicant(userId);
        Applicant applicant = toApplicant(applicantRow);
        List<VersionRow> versions = mapper.findCurrentVersions(null, today);
        Map<Long, PolicyRules> rules = rulesLoader.load(versions, regionIds(applicantRow));

        List<EligibilitySummary> assessed = versions.stream()
                .map(v -> new EligibilitySummary(v.policyId(), v.title(), v.applicationStatus(), v.applicationEndDate(),
                        EligibilityEngine.evaluate(applicant, rules.get(v.versionId()), today).status()))
                .toList();
        Map<AssessmentStatus, Long> counts = new EnumMap<>(AssessmentStatus.class);
        for (AssessmentStatus status : AssessmentStatus.values()) {
            counts.put(status, 0L);
        }
        assessed.forEach(s -> counts.merge(s.result(), 1L, Long::sum));

        List<EligibilitySummary> all = assessed.stream()
                .filter(s -> resultFilter == null || resultFilter.isEmpty() || resultFilter.contains(s.result()))
                .sorted(Comparator.comparingInt((EligibilitySummary s) -> RESULT_ORDER.indexOf(s.result()))
                        .thenComparingInt(s -> STATUS_ORDER.indexOf(s.applicationStatus()))
                        .thenComparing(EligibilityService::byEndDate)
                        .thenComparing(EligibilitySummary::title))
                .toList();
        List<EligibilitySummary> items = all.stream().skip((long) page * size).limit(size).toList();
        return new EligibilityPageResponse(items, counts, page, size, all.size());
    }

    // 같은 모집 상태끼리 비교한다. 마감 임박 순, 마감된 정책은 최근 마감 순(정책 목록과 같은 규칙), 날짜 없으면 뒤
    private static int byEndDate(EligibilitySummary a, EligibilitySummary b) {
        Comparator<LocalDate> order = a.applicationStatus() == ApplicationStatus.CLOSED
                ? Comparator.nullsLast(Comparator.reverseOrder()) : Comparator.nullsLast(Comparator.naturalOrder());
        return order.compare(a.applicationEndDate(), b.applicationEndDate());
    }

    private ApplicantRow findApplicant(long userId) {
        return mapper.findApplicant(userId).orElseThrow(() -> new BusinessException(ErrorCode.PROFILE_NOT_FOUND));
    }

    private static List<Long> regionIds(ApplicantRow row) {
        return List.of(row.residenceRegionId(), row.residenceSidoId());
    }

    private static Applicant toApplicant(ApplicantRow row) {
        return new Applicant(row.dateOfBirth(), row.residenceRegionId(), row.residenceSidoId(), row.employmentStatus(),
                answer(row.personalIncomeStatus(), row.personalAnnualGrossIncome(), row.personalIncomeReferenceYear()),
                answer(row.householdIncomeStatus(), row.householdAnnualGrossIncome(), row.householdIncomeReferenceYear()),
                answer(row.householdSizeStatus(), row.householdSize() == null ? null : row.householdSize().longValue(), null),
                row.educationLevel(), row.marriage(), row.gender(), extras(row.employmentExtras()),
                "PROVIDED".equals(row.employmentExtrasStatus()), extras(row.specialTargets()),
                "PROVIDED".equals(row.specialTargetsStatus()));
    }

    private static Set<String> extras(String joined) {
        return joined == null || joined.isEmpty() ? Set.of() : Set.of(joined.split(","));
    }

    private static Answer answer(String status, Long value, Integer referenceYear) {
        return "PROVIDED".equals(status) ? new Answer(true, value, referenceYear) : Answer.MISSING;
    }
}
