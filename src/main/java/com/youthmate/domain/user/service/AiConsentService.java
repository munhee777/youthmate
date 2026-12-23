package com.youthmate.domain.user.service;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserConsent;
import com.youthmate.domain.user.enums.ConsentType;
import com.youthmate.domain.user.repository.UserConsentRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// AI 초안 생성 때 개인정보가 OpenAI로 전송되는 것에 대한 별도 동의. 안내 문구 버전이 바뀌면 다시 받는다
@Service
@RequiredArgsConstructor
public class AiConsentService {

    private final UserConsentRepository consentRepository;
    private final UserRepository userRepository;
    private final AuthProperties authProperties;

    @Transactional(readOnly = true)
    public boolean isAgreed(long userId) {
        return find(userId).filter(c -> c.getWithdrawnAt() == null).isPresent();
    }

    @Transactional
    public void agree(long userId) {
        // 동의가 겹쳐도 한 행만 생기도록 직렬화
        User user = userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        find(userId).ifPresentOrElse(
                c -> c.agreeAgain(Instant.now()),
                () -> consentRepository.save(UserConsent.agree(user,
                        ConsentType.AI_TRANSFER, authProperties.aiTransferVersion())));
    }

    @Transactional
    public void withdraw(long userId) {
        find(userId).ifPresent(c -> c.withdraw(Instant.now()));
    }

    private java.util.Optional<UserConsent> find(long userId) {
        return consentRepository.findByUserIdAndConsentTypeAndDocumentVersion(
                userId, ConsentType.AI_TRANSFER, authProperties.aiTransferVersion());
    }
}
