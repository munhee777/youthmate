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

/** 메일 인증·비밀번호 재설정용 일회용 토큰. 원문은 메일로만 보내고 여기에는 SHA-256 해시만 저장한다. */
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
}
