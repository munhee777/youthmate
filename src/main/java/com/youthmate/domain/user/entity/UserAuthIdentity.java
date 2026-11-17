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

    public static UserAuthIdentity local(User user, String email, String passwordHash) {
        if (user.getId() == null) {
            throw new IllegalStateException("LOCAL 수단은 저장된 사용자에게만 만들 수 있습니다.");
        }
        return new UserAuthIdentity(user, AuthProvider.LOCAL, String.valueOf(user.getId()),
                normalizeEmail(email), passwordHash);
    }

    public static UserAuthIdentity social(User user, AuthProvider provider, String providerSubject) {
        if (provider == AuthProvider.LOCAL) {
            throw new IllegalArgumentException("소셜 수단에는 LOCAL을 쓸 수 없습니다.");
        }
        return new UserAuthIdentity(user, provider, providerSubject, null, null);
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public void markEmailVerified(Instant now) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = now;
        }
    }

    public void changePassword(String newPasswordHash) {
        if (provider != AuthProvider.LOCAL) {
            throw new IllegalStateException("LOCAL 수단만 비밀번호를 바꿀 수 있습니다.");
        }
        this.passwordHash = newPasswordHash;
    }

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
