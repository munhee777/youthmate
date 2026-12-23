package com.youthmate.domain.application.service;

import com.youthmate.domain.application.dto.ApplicationDetailResponse;
import com.youthmate.domain.application.dto.ApplicationPageResponse;
import com.youthmate.domain.application.dto.ChangeStatusRequest;
import com.youthmate.domain.application.entity.PolicyApplication;
import com.youthmate.domain.application.enums.ApplicationProgress;
import com.youthmate.domain.application.repository.ApplicationQueryMapper;
import com.youthmate.domain.application.repository.PolicyApplicationRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApplicationService {

    private final PolicyApplicationRepository applicationRepository;
    private final ApplicationQueryMapper applicationQueryMapper;
    private final UserRepository userRepository;
    private final EntityManager entityManager;

    @Transactional
    public ApplicationDetailResponse start(long userId, long policyId) {
        // 같은 사용자의 동시 요청이 둘 다 "진행 중 없음"을 보고 중복 생성하지 않도록 직렬화
        userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        long versionId = applicationQueryMapper.findCurrentVersionId(policyId)
                .orElseThrow(() -> new BusinessException(ErrorCode.POLICY_NOT_FOUND));
        if (applicationQueryMapper.existsInProgress(userId, policyId)) {
            throw new BusinessException(ErrorCode.APPLICATION_IN_PROGRESS);
        }
        PolicyApplication application = applicationRepository.save(
                PolicyApplication.start(userId, versionId, Instant.now()));
        return detailAfterWrite(userId, application.getId());
    }

    @Transactional
    public ApplicationDetailResponse changeStatus(long userId, long applicationId, ChangeStatusRequest request) {
        // 겹친 변경이 같은 이전 상태를 보고 이력을 두 번 남기거나 취소를 되살리지 않도록 직렬화
        userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        PolicyApplication application = applicationRepository.findByIdAndUserIdForUpdate(applicationId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
        // 끝난 신청을 진행 중으로 되돌릴 때도 같은 정책의 진행 중 신청은 하나만 남아야 한다
        ApplicationProgress current = application.getStatus();
        boolean reopen = (current == ApplicationProgress.APPROVED || current == ApplicationProgress.REJECTED)
                && (request.status() == ApplicationProgress.PREPARING || request.status() == ApplicationProgress.SUBMITTED);
        if (reopen) {
            long policyId = applicationQueryMapper.findOne(userId, applicationId, today())
                    .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND)).policyId();
            if (applicationQueryMapper.existsInProgress(userId, policyId)) {
                throw new BusinessException(ErrorCode.APPLICATION_IN_PROGRESS);
            }
        }
        application.changeStatus(request.status(), request.submittedAt(), Instant.now());
        return detailAfterWrite(userId, applicationId);
    }

    @Transactional(readOnly = true)
    public ApplicationDetailResponse detail(long userId, long applicationId) {
        return applicationQueryMapper.findOne(userId, applicationId, today())
                .map(row -> new ApplicationDetailResponse(row, applicationQueryMapper.findHistory(applicationId)))
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Optional<Long> findInProgressId(long userId, long policyId) {
        return applicationQueryMapper.findInProgressId(userId, policyId);
    }

    @Transactional(readOnly = true)
    public ApplicationPageResponse list(long userId, List<ApplicationProgress> statuses, int page, int size) {
        return new ApplicationPageResponse(
                applicationQueryMapper.findByUser(userId, statuses, today(), size, (long) page * size),
                page, size, applicationQueryMapper.countByUser(userId, statuses));
    }

    // MyBatis는 JPA 쓰기 지연 내용을 보지 못하므로 먼저 DB에 반영
    private ApplicationDetailResponse detailAfterWrite(long userId, long applicationId) {
        entityManager.flush();
        return detail(userId, applicationId);
    }

    private static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Seoul"));
    }
}
