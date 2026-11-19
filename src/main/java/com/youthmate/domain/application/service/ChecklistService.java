package com.youthmate.domain.application.service;

import com.youthmate.domain.application.dto.ChecklistResponse;
import com.youthmate.domain.application.entity.PolicyApplication;
import com.youthmate.domain.application.enums.ApplicationProgress;
import com.youthmate.domain.application.repository.ApplicationQueryMapper;
import com.youthmate.domain.application.repository.ChecklistProgressRepository;
import com.youthmate.domain.application.repository.PolicyApplicationRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChecklistService {

    private static final Set<ApplicationProgress> EDITABLE = Set.of(ApplicationProgress.PREPARING, ApplicationProgress.SUBMITTED);

    private final PolicyApplicationRepository applicationRepository;
    private final ChecklistProgressRepository progressRepository;
    private final ApplicationQueryMapper applicationQueryMapper;

    @Transactional(readOnly = true)
    public ChecklistResponse get(long userId, long applicationId) {
        ownedApplication(userId, applicationId);
        return ChecklistResponse.of(applicationQueryMapper.findChecklist(applicationId));
    }

    @Transactional
    public void complete(long userId, long applicationId, long itemId) {
        editableItem(userId, applicationId, itemId);
        progressRepository.completeIfAbsent(applicationId, itemId);
    }

    @Transactional
    public void uncomplete(long userId, long applicationId, long itemId) {
        editableItem(userId, applicationId, itemId);
        progressRepository.uncomplete(applicationId, itemId);
    }

    // 항목이 신청을 시작한 버전에 속하는지는 DB 제약이 아니라 여기서 확인한다(ERD 4장)
    private void editableItem(long userId, long applicationId, long itemId) {
        PolicyApplication application = ownedApplication(userId, applicationId);
        if (!applicationQueryMapper.isChecklistItemOf(applicationId, itemId)) {
            throw new BusinessException(ErrorCode.CHECKLIST_ITEM_NOT_FOUND);
        }
        if (!EDITABLE.contains(application.getStatus())) {
            throw new BusinessException(ErrorCode.APPLICATION_FINISHED);
        }
    }

    private PolicyApplication ownedApplication(long userId, long applicationId) {
        return applicationRepository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_NOT_FOUND));
    }
}
