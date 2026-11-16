package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.EmailTokenPurpose;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "auth_email_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthEmailToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "identity_id")
    private UserAuthIdentity identity;

    @Enumerated(EnumType.STRING)
    private EmailTokenPurpose purpose;

    private String tokenHash;

    private Instant expiresAt;

    private Instant usedAt;

    @CreationTimestamp
    private Instant createdAt;

    private AuthEmailToken(UserAuthIdentity identity, EmailTokenPurpose purpose,
                           String tokenHash, Instant expiresAt) {
        this.identity = identity;
        this.purpose = purpose;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public static AuthEmailToken issue(UserAuthIdentity identity, EmailTokenPurpose purpose,
                                       String tokenHash, Instant expiresAt) {
        return new AuthEmailToken(identity, purpose, tokenHash, expiresAt);
    }

    public boolean isUsed() {
        return usedAt != null;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public void invalidate(Instant now) {
        if (usedAt == null) {
            usedAt = now;
        }
    }

    public void use(Instant now) {
        if (usedAt != null) {
            throw new IllegalStateException("이미 사용된 토큰입니다.");
        }
        usedAt = now;
    }
}
