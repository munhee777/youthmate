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
        // 기존 계정이어도 해시를 계산해 응답 시간으로 가입 여부가 드러나지 않게 함
        String passwordHash = passwordEncoder.encode(password);

        if (find(normalizedEmail).isEmpty()) {
            registerNew(normalizedEmail, passwordHash);
        }
        UserAuthIdentity identity = find(normalizedEmail).orElseThrow();
        if (identity.isEmailVerified()) {
            eventPublisher.publishEvent(new AuthMailEvent.AlreadyRegistered(normalizedEmail));
        } else {
            emailVerificationService.issueVerification(identity);
        }
    }

    private Optional<UserAuthIdentity> find(String normalizedEmail) {
        return identityRepository.findByProviderAndLoginEmailNormalized(AuthProvider.LOCAL, normalizedEmail);
    }

    private void registerNew(String normalizedEmail, String passwordHash) {
        User user = userRepository.save(User.create());
        if (identityRepository.insertLocalIfAbsent(user.getId(), normalizedEmail, passwordHash) == 0) {
            // 같은 이메일의 다른 가입이 먼저 끝났다. 그 계정으로 이어간다
            userRepository.delete(user);
            return;
        }
        consentRepository.save(UserConsent.agree(user, ConsentType.TERMS_OF_SERVICE, authProperties.termsVersion()));
        consentRepository.save(UserConsent.agree(user, ConsentType.PRIVACY_COLLECTION, authProperties.privacyVersion()));
    }
}
