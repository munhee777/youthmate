package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.AuthProvider;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

/**
 * 사용자의 로그인 수단. 사용자당 제공자별 하나.
 * LOCAL은 이메일·비밀번호 해시가 필수이고 소셜 수단은 둘 다 없다(DB CHECK와 같은 규칙).
 */
@Entity
@Table(name = "user_auth_identities")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAuthIdentity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    private AuthProvider provider;

    private String providerSubject;

    private String loginEmailNormalized;

    private String passwordHash;

    private Instant emailVerifiedAt;

    @CreationTimestamp
    private Instant createdAt;

    private UserAuthIdentity(User user, AuthProvider provider, String providerSubject,
                             String loginEmailNormalized, String passwordHash) {
        this.user = user;
        this.provider = provider;
        this.providerSubject = providerSubject;
        this.loginEmailNormalized = loginEmailNormalized;
        this.passwordHash = passwordHash;
    }

    /** 이메일·비밀번호 수단. 식별자는 사용자 ID라 사용자를 먼저 저장해야 한다. */
    public static UserAuthIdentity local(User user, String email, String passwordHash) {
        if (user.getId() == null) {
            throw new IllegalStateException("LOCAL 수단은 저장된 사용자에게만 만들 수 있습니다.");
        }
        return new UserAuthIdentity(user, AuthProvider.LOCAL, String.valueOf(user.getId()),
                normalizeEmail(email), passwordHash);
    }

    /** 소셜 수단. 식별자는 제공자가 준 사용자 고유 값이다. */
    public static UserAuthIdentity social(User user, AuthProvider provider, String providerSubject) {
        if (provider == AuthProvider.LOCAL) {
            throw new IllegalArgumentException("소셜 수단에는 LOCAL을 쓸 수 없습니다.");
        }
        return new UserAuthIdentity(user, provider, providerSubject, null, null);
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    /** 메일 인증 완료. 이미 인증된 경우 처음 인증 시각을 유지한다. */
    public void markEmailVerified(Instant now) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = now;
        }
    }

    /** DB CHECK(login_email_normalized = lower(btrim(...)))와 같은 정규화. */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
