package com.youthmate.domain.eligibility.service;

import com.youthmate.domain.eligibility.dto.EligibilityPageResponse;
import com.youthmate.domain.eligibility.dto.EligibilityResponse;
import com.youthmate.domain.eligibility.dto.EligibilityRows.ApplicantRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.OtherConditionRow;
import com.youthmate.domain.eligibility.dto.EligibilityRows.VersionRow;
import com.youthmate.domain.eligibility.dto.EligibilitySummary;
import com.youthmate.domain.eligibility.dto.MyPolicyResult;
import com.youthmate.domain.eligibility.engine.Applicant;
import com.youthmate.domain.eligibility.engine.Applicant.Answer;
import com.youthmate.domain.eligibility.engine.EligibilityEngine;
import com.youthmate.domain.eligibility.engine.EligibilityResult.ConditionOutcome;
import com.youthmate.domain.eligibility.engine.EligibilityResult;
import com.youthmate.domain.eligibility.engine.PolicyRules;
import com.youthmate.domain.eligibility.entity.EligibilityAssessment;
import com.youthmate.domain.eligibility.entity.UserConditionAnswer;
import com.youthmate.domain.eligibility.enums.AssessmentStatus;
import com.youthmate.domain.eligibility.enums.ConditionAnswer;
import com.youthmate.domain.eligibility.enums.QuestionKind;
import com.youthmate.domain.eligibility.enums.SelfCheck;
import com.youthmate.domain.eligibility.repository.ConditionQuestionTextRepository;
import com.youthmate.domain.eligibility.repository.EligibilityAssessmentRepository;
import com.youthmate.domain.eligibility.repository.EligibilityQueryMapper;
import com.youthmate.domain.eligibility.repository.UserConditionAnswerRepository;
import com.youthmate.domain.eligibility.entity.ConditionQuestionText;
import com.youthmate.domain.policy.enums.ApplicationStatus;
import com.youthmate.domain.policy.enums.ExtractionStatus;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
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
    private final UserConditionAnswerRepository answerRepository;
    private final ConditionQuestionTextRepository textRepository;
    private final UserRepository userRepository;

    // 나이·모집 기간이 날짜에 따라 바뀌므로 매번 계산하고, 같은 (사용자, 버전, revision) 행은 갱신해 이력으로 남긴다
    @Transactional
    public EligibilityResponse assess(long userId, long policyId) {
        return assess(userId, policyId, Map.of());
    }

    // transientAnswers: 저장하지 않는 민감 조건의 답(조건 ID별). 다른 조건의 값은 무시한다
    @Transactional
    public EligibilityResponse assess(long userId, long policyId, Map<Long, ConditionAnswer> transientAnswers) {
        // 상세 화면을 겹쳐 열어도 같은 판정 행이 두 번 생기지 않도록 직렬화
        userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        LocalDate today = LocalDate.now(KOREA);
        ApplicantRow applicantRow = findApplicant(userId);
        VersionRow version = findCurrentVersion(policyId, today);
        PolicyRules rules = rulesLoader.load(List.of(version), regionIds(applicantRow)).get(version.versionId());
        Applicant applicant = toApplicant(applicantRow);
        EligibilityResult result = EligibilityEngine.evaluate(applicant, rules, today);

        EligibilityAssessment assessment = assessmentRepository
                .findByUserIdAndPolicyVersionIdAndProfileRevision(userId, version.versionId(), applicantRow.profileRevision())
                .orElseGet(() -> EligibilityAssessment.create(userId, version.versionId(), applicantRow.profileRevision()));
        assessment.record(result.status(), result.conditions(), Instant.now());
        assessmentRepository.save(assessment);

        // 확인 필요일 때만 묻는다. 충족·미충족이면 답이 판정 표시를 흐리기만 한다.
        // 결과에서 빠진 조건(이미 충족한 묶음의 대안)은 화면에 없으므로 옛 답도 쓰지 않는다
        Set<Long> shown = result.conditions().stream().map(ConditionOutcome::conditionId).collect(Collectors.toSet());
        List<Question> questions = result.status() == AssessmentStatus.NEEDS_REVIEW
                ? questions(userId, version.versionId(), transientAnswers).stream()
                        .filter(q -> shown.contains(q.conditionId())).toList()
                : List.of();
        Map<Long, Question> byCondition = questions.stream()
                .collect(Collectors.toMap(Question::conditionId, Function.identity()));
        return new EligibilityResponse(policyId, version.title(), result.status(), result.openToAll(),
                new EligibilityResponse.Outcome(result.region().result(), result.region().reason()),
                result.rulesReason(),
                result.conditions().stream()
                        .map(c -> {
                            Question q = byCondition.get(c.conditionId());
                            return new EligibilityResponse.ConditionOutcome(c.conditionId(), c.result(), c.reason(),
                                    q == null ? null : q.kind(), q == null ? null : q.exclusion(),
                                    q == null ? null : q.answer(), q == null ? null : q.displayText(),
                                    q == null ? null : q.sourceText());
                        })
                        .toList(),
                applicantRow.profileRevision(), assessment.getEvaluatedAt(),
                selfCheck(questions, applicant, rules, today));
    }

    @Transactional
    public void answer(long userId, long policyId, long conditionId, ConditionAnswer answer) {
        OtherConditionRow condition = findOtherCondition(policyId, conditionId);
        QuestionKind kind = ConditionQuestions.classify(condition.sourceExcerpt());
        if (kind == QuestionKind.NOT_ASKABLE || kind == QuestionKind.SENSITIVE) {
            throw new BusinessException(ErrorCode.CONDITION_ANSWER_NOT_STORABLE);
        }
        // 탈퇴한 사용자의 남은 토큰이면 저장할 사용자가 없다
        userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        answerRepository.upsert(userId, ConditionQuestions.hash(condition.sourceExcerpt()), answer.name());
    }

    @Transactional
    public void removeAnswer(long userId, long policyId, long conditionId) {
        OtherConditionRow condition = findOtherCondition(policyId, conditionId);
        answerRepository.deleteByUserIdAndTextHash(userId, ConditionQuestions.hash(condition.sourceExcerpt()));
    }

    private record Question(long conditionId, QuestionKind kind, boolean exclusion, ConditionAnswer answer,
                            String displayText, String sourceText) {
    }

    // 저장된 답은 원문 해시로 찾으므로 같은 원문이면 다른 정책·새 버전의 조건에도 적용된다
    private List<Question> questions(long userId, long versionId, Map<Long, ConditionAnswer> transientAnswers) {
        List<OtherConditionRow> others = mapper.findOtherConditions(versionId);
        if (others.isEmpty()) {
            return List.of();
        }
        Set<String> hashes = others.stream().map(c -> ConditionQuestions.hash(c.sourceExcerpt()))
                .collect(Collectors.toSet());
        Map<String, ConditionAnswer> stored = answerRepository.findByUserIdAndTextHashIn(userId, hashes)
                .stream()
                .collect(Collectors.toMap(UserConditionAnswer::getTextHash, UserConditionAnswer::getAnswer));
        // 캐시는 AI 설정이 꺼져 있어도 읽는다
        Map<String, String> rewritten = textRepository.findByTextHashInAndStatus(hashes, ExtractionStatus.ACCEPTED)
                .stream()
                .collect(Collectors.toMap(ConditionQuestionText::getTextHash, ConditionQuestionText::getDisplayText));
        return others.stream()
                .map(c -> {
                    QuestionKind kind = ConditionQuestions.classify(c.sourceExcerpt());
                    ConditionAnswer answer = switch (kind) {
                        case NOT_ASKABLE -> null;
                        case SENSITIVE -> transientAnswers.get(c.id());
                        case CONDITION, EXCLUSION -> stored.get(ConditionQuestions.hash(c.sourceExcerpt()));
                    };
                    String displayText = kind == QuestionKind.CONDITION
                            ? rewritten.get(ConditionQuestions.hash(c.sourceExcerpt())) : null;
                    return new Question(c.id(), kind, ConditionQuestions.isExclusion(c.sourceExcerpt()), answer,
                            displayText != null ? displayText : ConditionQuestions.tidy(c.sourceExcerpt()),
                            c.sourceExcerpt());
                })
                .toList();
    }

    // 결과는 바꾸지 않고 표시만 한다. 원문에 우대 조건·기업 대상 문장이 섞여 있어 "해당 안 됨"을 미충족으로 볼 수 없다
    private static SelfCheck selfCheck(List<Question> questions, Applicant applicant, PolicyRules rules, LocalDate today) {
        Set<Long> confirmed = new HashSet<>();
        for (Question q : questions) {
            if (q.answer() == null || q.answer() == ConditionAnswer.UNSURE) {
                continue;
            }
            ConditionAnswer meets = q.exclusion() ? ConditionAnswer.NOT_APPLIES : ConditionAnswer.APPLIES;
            if (q.answer() != meets) {
                return SelfCheck.SOME_DENIED;
            }
            confirmed.add(q.conditionId());
        }
        if (confirmed.isEmpty()) {
            return null;
        }
        return EligibilityEngine.evaluateAssuming(applicant, rules, today, confirmed).status() == AssessmentStatus.ELIGIBLE
                ? SelfCheck.ALL_CONFIRMED : null;
    }

    private VersionRow findCurrentVersion(long policyId, LocalDate today) {
        return mapper.findCurrentVersions(policyId, today).stream().findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.POLICY_NOT_FOUND));
    }

    private OtherConditionRow findOtherCondition(long policyId, long conditionId) {
        VersionRow version = findCurrentVersion(policyId, LocalDate.now(KOREA));
        return mapper.findOtherConditions(version.versionId()).stream()
                .filter(c -> c.id() == conditionId)
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.CONDITION_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public EligibilityPageResponse list(long userId, List<AssessmentStatus> resultFilter, boolean includeClosed,
                                        int page, int size) {
        LocalDate today = LocalDate.now(KOREA);
        ApplicantRow applicantRow = findApplicant(userId);
        Applicant applicant = toApplicant(applicantRow);
        // 마감 정책은 판정하기 전에 빼서 목록과 개수가 같은 기준이 되게 한다
        List<VersionRow> versions = mapper.findCurrentVersions(null, today).stream()
                .filter(v -> includeClosed || v.applicationStatus() != ApplicationStatus.CLOSED)
                .toList();
        Map<Long, PolicyRules> rules = rulesLoader.load(versions, regionIds(applicantRow));

        List<Assessed> assessed = versions.stream()
                .map(v -> {
                    PolicyRules policyRules = rules.get(v.versionId());
                    EligibilityResult result = EligibilityEngine.evaluate(applicant, policyRules, today);
                    return new Assessed(
                            new EligibilitySummary(v.policyId(), v.title(), v.applicationStatus(), v.applicationEndDate(),
                                    result.status(), result.openToAll()),
                            EligibilityEngine.relevance(policyRules, result),
                            v.applicationStatus() == ApplicationStatus.UPCOMING ? v.applicationStartDate() : null);
                })
                .toList();
        Map<AssessmentStatus, Long> counts = new EnumMap<>(AssessmentStatus.class);
        for (AssessmentStatus status : AssessmentStatus.values()) {
            counts.put(status, 0L);
        }
        assessed.forEach(a -> counts.merge(a.summary().result(), 1L, Long::sum));

        // 같은 모집 상태 안에서는 내 조건에 더 맞는 정책을 위로, 조건이 없는 정책은 아래로 보낸다
        List<EligibilitySummary> all = assessed.stream()
                .filter(a -> resultFilter == null || resultFilter.isEmpty() || resultFilter.contains(a.summary().result()))
                .sorted(Comparator.comparingInt((Assessed a) -> RESULT_ORDER.indexOf(a.summary().result()))
                        .thenComparingInt(a -> STATUS_ORDER.indexOf(a.summary().applicationStatus()))
                        .thenComparing(Comparator.comparingInt(Assessed::relevance).reversed())
                        .thenComparing(a -> a.summary().openToAll())
                        .thenComparing(Assessed::upcomingStart, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Assessed::summary, EligibilityService::byEndDate)
                        .thenComparing(a -> a.summary().title()))
                .map(Assessed::summary)
                .toList();
        List<EligibilitySummary> items = all.stream().skip((long) page * size).limit(size).toList();
        return new EligibilityPageResponse(items, counts, page, size, all.size());
    }

    // AI 검색 결과 배지용. 단건 판정(assess)과 같은 엔진·같은 현재 버전으로 한 번에 돌린다. 프로필이 없으면 빈 값
    @Transactional(readOnly = true)
    public Optional<Map<Long, MyPolicyResult>> currentMyResults(long userId, Collection<Long> policyIds) {
        return currentResults(userId, policyIds).map(results -> results.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        e -> new MyPolicyResult(e.getKey(), e.getValue().status(), e.getValue().openToAll()))));
    }

    // 정책 목록 카드 배지용. 프로필이 없으면 빈 목록
    @Transactional(readOnly = true)
    public List<MyPolicyResult> myResults(long userId, Collection<Long> policyIds) {
        return List.copyOf(currentMyResults(userId, policyIds).orElse(Map.of()).values());
    }

    private Optional<Map<Long, EligibilityResult>> currentResults(long userId, Collection<Long> policyIds) {
        Optional<ApplicantRow> found = mapper.findApplicant(userId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        if (policyIds.isEmpty()) {
            return Optional.of(Map.of());
        }
        LocalDate today = LocalDate.now(KOREA);
        ApplicantRow applicantRow = found.get();
        Applicant applicant = toApplicant(applicantRow);
        List<VersionRow> versions = mapper.findCurrentVersionsByPolicyIds(policyIds, today);
        Map<Long, PolicyRules> rules = rulesLoader.load(versions, regionIds(applicantRow));
        Map<Long, EligibilityResult> results = new HashMap<>();
        for (VersionRow v : versions) {
            results.put(v.policyId(), EligibilityEngine.evaluate(applicant, rules.get(v.versionId()), today));
        }
        return Optional.of(results);
    }

    // upcomingStart: 모집 예정 정책의 시작일. 예정은 먼저 시작하는 순으로 보여 준다
    private record Assessed(EligibilitySummary summary, int relevance, LocalDate upcomingStart) {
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
