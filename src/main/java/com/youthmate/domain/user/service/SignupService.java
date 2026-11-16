package com.youthmate.domain.user.service;

import com.youthmate.domain.user.config.AuthProperties;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserAuthIdentity;
import com.youthmate.domain.user.entity.UserConsent;
import com.youthmate.domain.user.enums.AuthProvider;
import com.youthmate.domain.user.enums.ConsentType;
import com.youthmate.domain.user.mail.AuthMailEvent;
import com.youthmate.domain.user.repository.UserAuthIdentityRepository;
import com.youthmate.domain.user.repository.UserConsentRepository;
import com.youthmate.domain.user.repository.UserRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이메일·비밀번호 가입. 결과와 관계없이 호출자에게 같은 응답을 주도록 설계했다(계정 열거 방지).
 * - 새 이메일: 사용자·LOCAL 수단·동의 2건 저장 후 인증 메일
 * - 미인증 기존 계정: 인증 메일 재발송(기존 비밀번호 유지, 새 비밀번호는 버림)
 * - 인증된 기존 계정: "이미 가입됨" 안내 메일
 */
@Service
@RequiredArgsConstructor
public class SignupService {

    private final UserRepository userRepository;
    private final UserAuthIdentityRepository identityRepository;
    private final UserConsentRepository consentRepository;
    private final EmailVerificationService emailVerificationService;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final AuthProperties authProperties;

    @Transactional
    public void signup(String email, String password) {
        String normalizedEmail = UserAuthIdentity.normalizeEmail(email);
        // 기존 계정이어도 해시를 계산해 경로별 응답 시간을 비슷하게 맞춘다(BCrypt는 수십~수백 ms)
        String passwordHash = passwordEncoder.encode(password);

        Optional<UserAuthIdentity> existing =
                identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, normalizedEmail);
        if (existing.isEmpty()) {
            registerNew(normalizedEmail, passwordHash);
        } else if (existing.get().isEmailVerified()) {
            eventPublisher.publishEvent(new AuthMailEvent.AlreadyRegistered(normalizedEmail));
        } else {
            emailVerificationService.issueVerification(existing.get());
        }
    }

    private void registerNew(String normalizedEmail, String passwordHash) {
        User user = userRepository.save(User.create());  // IDENTITY: 여기서 ID가 생긴다
        UserAuthIdentity identity = identityRepository.save(
                UserAuthIdentity.local(user, normalizedEmail, passwordHash));
        consentRepository.save(UserConsent.agree(user, ConsentType.TERMS_OF_SERVICE, authProperties.termsVersion()));
        consentRepository.save(UserConsent.agree(user, ConsentType.PRIVACY_COLLECTION, authProperties.privacyVersion()));
        emailVerificationService.issueVerification(identity);
    }
}
