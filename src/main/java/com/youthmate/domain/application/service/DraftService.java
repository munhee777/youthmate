package com.youthmate.domain.application.service;

import com.youthmate.domain.application.draft.ApplicantFields;
import com.youthmate.domain.application.draft.DraftInput;
import com.youthmate.domain.application.draft.DraftProperties;
import com.youthmate.domain.application.draft.DraftWriter;
import com.youthmate.domain.application.draft.DraftWriter.CommonDraft;
import com.youthmate.domain.application.dto.DraftItemResponse;
import com.youthmate.domain.application.dto.DraftResponse;
import com.youthmate.domain.application.entity.ApplicationDraft;
import com.youthmate.domain.application.entity.PolicyApplication;
import com.youthmate.domain.application.enums.DraftQuestionType;
import com.youthmate.domain.application.repository.ApplicationDraftRepository;
import com.youthmate.domain.application.repository.ApplicationQueryMapper;
import com.youthmate.domain.application.repository.PolicyApplicationRepository;
import com.youthmate.domain.user.service.AiConsentService;
import com.youthmate.domain.user.service.ProfileService;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import com.youthmate.global.ratelimit.RateLimiter;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class DraftService {

    static final int MAX_CUSTOM_QUESTIONS = 10;
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    // 한국 날짜가 키에 들어가므로 하루보다 조금 길게 둔다
    private static final Duration LIMIT_WINDOW = Duration.ofHours(25);
    // OpenAI 제한 시간 30초 × 재시도 포함보다 길게 둔다
    private static final Duration BUSY_TTL = Duration.ofSeconds(90);

    private final PolicyApplicationRepository applicationRepository;
    private final ApplicationDraftRepository draftRepository;
    private final ApplicationQueryMapper applicationQueryMapper;
    private final ProfileService profileService;
    private final AiConsentService aiConsentService;
    private final DraftWriter writer;
    private final DraftProperties properties;
    private final RateLimiter rateLimiter;
    private final TransactionTemplate transaction;

    @Transactional(readOnly = true)
    public DraftResponse get(long userId, long applicationId) {
        PolicyApplication application = owned(userId, applicationId);
        LocalDate today = LocalDate.now(KOREA);
        List<DraftInput.Field> fields = findProfile(userId, today);
        long remaining = Math.max(0, properties.userDailyLimit() - rateLimiter.count(userKey(userId, today)));
        List<DraftItemResponse> items = draftRepository.findByApplicationIdOrderBySortOrderAscIdAsc(applicationId)
                .stream().map(DraftItemResponse::from).toList();
        return new DraftResponse(application.getDraftNote(), application.isEditable(), remaining, fields == null,
                aiConsentService.isAgreed(userId),
                fields == null ? List.of() : fields, items);
    }

    @Transactional
    public void saveNote(long userId, long applicationId, String note) {
        editable(userId, applicationId).changeDraftNote(note);
    }

    // AI 호출은 수 초가 걸리므로 DB 트랜잭션 밖에서 하고, 결과만 짧은 트랜잭션으로 저장한다
    public DraftResponse generateCommon(long userId, long applicationId) {
        DraftInput input = transaction.execute(status -> prepare(userId, applicationId));
        CommonDraft result = callWithLimit(userId, () -> writer.writeCommon(input));
        transaction.executeWithoutResult(status -> {
            editable(userId, applicationId);
            Map<DraftQuestionType, ApplicationDraft> existing = draftRepository
                    .findByApplicationIdOrderBySortOrderAscIdAsc(applicationId).stream()
                    .filter(d -> d.getQuestionType().isCommon())
                    .collect(Collectors.toMap(ApplicationDraft::getQuestionType, Function.identity()));
            Instant now = Instant.now();
            Map<DraftQuestionType, String> texts = Map.of(DraftQuestionType.MOTIVATION, result.motivation(),
                    DraftQuestionType.INTRODUCTION, result.introduction(), DraftQuestionType.PLAN, result.plan());
            texts.forEach((type, text) -> {
                ApplicationDraft draft = existing.getOrDefault(type, ApplicationDraft.common(applicationId, type));
                draft.applyGenerated(text, writer.model(), now);
                draftRepository.save(draft);
            });
        });
        return get(userId, applicationId);
    }

    @Transactional
    public DraftItemResponse addCustom(long userId, long applicationId, String question, Integer charLimit) {
        editable(userId, applicationId);
        if (draftRepository.countByApplicationIdAndQuestionType(applicationId, DraftQuestionType.CUSTOM)
                >= MAX_CUSTOM_QUESTIONS) {
            throw new BusinessException(ErrorCode.DRAFT_QUESTION_LIMIT);
        }
        int nextOrder = draftRepository.findByApplicationIdOrderBySortOrderAscIdAsc(applicationId).stream()
                .mapToInt(ApplicationDraft::getSortOrder).max().orElse(DraftQuestionType.PLAN.ordinal()) + 1;
        return DraftItemResponse.from(
                draftRepository.save(ApplicationDraft.custom(applicationId, question.strip(), charLimit, nextOrder)));
    }

    public DraftItemResponse generateOne(long userId, long applicationId, long draftId) {
        record Target(DraftInput input, String question, Integer charLimit) {
        }
        Target target = transaction.execute(status -> {
            ApplicationDraft draft = ownedDraft(applicationId, draftId);
            return new Target(prepare(userId, applicationId), draft.getQuestion(), draft.getCharLimit());
        });
        String text = callWithLimit(userId, () -> writer.writeCustom(target.input(), target.question(), target.charLimit()));
        return transaction.execute(status -> {
            editable(userId, applicationId);
            ApplicationDraft draft = ownedDraft(applicationId, draftId);
            draft.applyGenerated(text, writer.model(), Instant.now());
            return DraftItemResponse.from(draft);
        });
    }

    @Transactional
    public DraftItemResponse updateAnswer(long userId, long applicationId, long draftId, String answer) {
        editable(userId, applicationId);
        ApplicationDraft draft = ownedDraft(applicationId, draftId);
        draft.editAnswer(answer);
        return DraftItemResponse.from(draft);
    }

    @Transactional
    public void deleteCustom(long userId, long applicationId, long draftId) {
        editable(userId, applicationId);
        ApplicationDraft draft = ownedDraft(applicationId, draftId);
        if (draft.getQuestionType().isCommon()) {
            throw new BusinessException(ErrorCode.DRAFT_NOT_CUSTOM);
        }
        draftRepository.delete(draft);
    }

    // 한도는 호출 전에 먼저 잡고 실패하면 돌려준다(동시 요청이 한도를 넘지 못하게). 한 사용자는 한 번에 하나만 생성한다
    private <T> T callWithLimit(long userId, Supplier<T> call) {
        LocalDate today = LocalDate.now(KOREA);
        String userKey = userKey(userId, today);
        String serviceKey = "draft-all:" + today.format(DateTimeFormatter.BASIC_ISO_DATE);
        String busyKey = "draft-busy:" + userId;
        if (!rateLimiter.tryAcquire(busyKey, BUSY_TTL)) {
            throw new BusinessException(ErrorCode.DRAFT_IN_PROGRESS);
        }
        boolean userReserved = false;
        boolean serviceReserved = false;
        try {
            rateLimiter.reserve(userKey, properties.userDailyLimit(), LIMIT_WINDOW, ErrorCode.DRAFT_USER_LIMIT);
            userReserved = true;
            rateLimiter.reserve(serviceKey, properties.serviceDailyLimit(), LIMIT_WINDOW, ErrorCode.DRAFT_SERVICE_LIMIT);
            serviceReserved = true;
            return call.get();
        } catch (RuntimeException e) {
            if (serviceReserved) {
                rateLimiter.release(serviceKey);
            }
            if (userReserved) {
                rateLimiter.release(userKey);
            }
            throw e;
        } finally {
            rateLimiter.reset(busyKey);
        }
    }

    private DraftInput prepare(long userId, long applicationId) {
        PolicyApplication application = editable(userId, applicationId);
        DraftInput.PolicyPart policy = applicationQueryMapper.findDraftPolicy(application.getPolicyVersionId())
                .orElseThrow(() -> new BusinessException(ErrorCode.POLICY_NOT_FOUND));
        List<DraftInput.Field> fields = Optional.ofNullable(findProfile(userId, LocalDate.now(KOREA)))
                .orElseThrow(() -> new BusinessException(ErrorCode.PROFILE_NOT_FOUND));
        if (!aiConsentService.isAgreed(userId)) {
            throw new BusinessException(ErrorCode.AI_CONSENT_REQUIRED);
        }
        return new DraftInput(policy, fields, application.getDraftNote());
    }

    private List<DraftInput.Field> findProfile(long userId, LocalDate today) {
        try {
            return ApplicantFields.of(profileService.find(userId), today);
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.PROFILE_NOT_FOUND) {
                return null;
            }
            throw e;
        }
    }

    private PolicyApplication owned(long userId, long applicationId) {
        return applicationRepository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
    }

    // 신청 행을 잠가 겹친 쓰기가 옛 상태를 덮어쓰거나, 문항 한도를 넘거나, 지운 문항을 다시 지우지 않게 한다
    private PolicyApplication editable(long userId, long applicationId) {
        PolicyApplication application = applicationRepository.findByIdAndUserIdForUpdate(applicationId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        if (!application.isEditable()) {
            throw new BusinessException(ErrorCode.APPLICATION_FINISHED);
        }
        return application;
    }

    private ApplicationDraft ownedDraft(long applicationId, long draftId) {
        return draftRepository.findByIdAndApplicationId(draftId, applicationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.DRAFT_NOT_FOUND));
    }

    private static String userKey(long userId, LocalDate today) {
        return "draft-user:" + userId + ":" + today.format(DateTimeFormatter.BASIC_ISO_DATE);
    }
}
