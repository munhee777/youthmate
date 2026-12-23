package com.youthmate.domain.policy.service;

import com.youthmate.domain.policy.dto.SavedPolicyPageResponse;
import com.youthmate.domain.policy.dto.SavedPolicyResponse;
import com.youthmate.domain.policy.repository.PolicyQueryMapper;
import com.youthmate.domain.policy.repository.SavedPolicyQueryMapper;
import com.youthmate.domain.policy.repository.SavedPolicyRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SavedPolicyService {

    private final SavedPolicyRepository savedPolicyRepository;
    private final SavedPolicyQueryMapper savedPolicyQueryMapper;
    private final PolicyQueryMapper policyQueryMapper;
    private final UserRepository userRepository;

    @Transactional
    public void save(long userId, long policyId) {
        if (!policyQueryMapper.isActive(policyId)) {
            throw new BusinessException(ErrorCode.POLICY_NOT_FOUND);
        }
        // 탈퇴한 사용자의 남은 토큰이면 저장할 사용자가 없다
        userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        savedPolicyRepository.saveIfAbsent(userId, policyId);
    }

    @Transactional(readOnly = true)
    public boolean isSaved(long userId, long policyId) {
        return savedPolicyRepository.existsByUserIdAndPolicyId(userId, policyId);
    }

    @Transactional
    public void remove(long userId, long policyId) {
        savedPolicyRepository.deleteByUserIdAndPolicyId(userId, policyId);
    }

    @Transactional(readOnly = true)
    public SavedPolicyPageResponse list(long userId, int page, int size) {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        return new SavedPolicyPageResponse(
                savedPolicyQueryMapper.findByUser(userId, today, size, (long) page * size).stream()
                        .map(SavedPolicyResponse::from)
                        .toList(),
                page, size, savedPolicyQueryMapper.countByUser(userId));
    }
}
