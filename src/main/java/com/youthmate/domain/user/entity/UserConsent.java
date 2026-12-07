package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.ConsentType;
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
@Table(name = "user_consents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Enumerated(EnumType.STRING)
    private ConsentType consentType;

    private String documentVersion;

    @CreationTimestamp
    private Instant consentedAt;

    private Instant withdrawnAt;

    private UserConsent(User user, ConsentType consentType, String documentVersion) {
        this.user = user;
        this.consentType = consentType;
        this.documentVersion = documentVersion;
    }

    public void withdraw(Instant at) {
        this.withdrawnAt = at;
    }

    public void agreeAgain(Instant at) {
        this.consentedAt = at;
        this.withdrawnAt = null;
    }

    public static UserConsent agree(User user, ConsentType consentType, String documentVersion) {
        return new UserConsent(user, consentType, documentVersion);
    }
}
