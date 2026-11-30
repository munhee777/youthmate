package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.SourceCode;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "policy_sources")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicySource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_id")
    private Policy policy;

    @Enumerated(EnumType.STRING)
    private SourceCode sourceCode;

    private String externalPolicyId;

    private String sourceUrl;

    private Instant lastCheckedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private String rawPayload;

    private String contentHash;

    private Instant sourceModifiedAt;

    private boolean ageConflict;

    private boolean periodConflict;

    @CreationTimestamp
    private Instant createdAt;

    public static PolicySource of(Policy policy, SourceCode sourceCode, String externalPolicyId) {
        PolicySource source = new PolicySource();
        source.policy = policy;
        source.sourceCode = sourceCode;
        source.externalPolicyId = externalPolicyId;
        return source;
    }

    public void recordFetch(String sourceUrl, String rawPayload, String contentHash, Instant sourceModifiedAt,
                            Instant now) {
        this.sourceUrl = sourceUrl;
        this.rawPayload = rawPayload;
        this.contentHash = contentHash;
        this.sourceModifiedAt = sourceModifiedAt;
        this.lastCheckedAt = now;
    }

    public void markConflicts(boolean ageConflict, boolean periodConflict) {
        this.ageConflict = ageConflict;
        this.periodConflict = periodConflict;
    }
}
