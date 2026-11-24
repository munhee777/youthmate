package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.PolicyCategory;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "policies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Policy {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    private Instant createdAt;

    private Instant archivedAt;

    @ElementCollection
    @CollectionTable(name = "policy_categories", joinColumns = @JoinColumn(name = "policy_id"))
    @Column(name = "category_code")
    @Enumerated(EnumType.STRING)
    private Set<PolicyCategory> categories = new HashSet<>();

    public static Policy create() {
        return new Policy();
    }

    public void archive(Instant now) {
        if (archivedAt == null) {
            archivedAt = now;
        }
    }

    public void restore() {
        archivedAt = null;
    }

    // 값이 같으면 건드리지 않아 불필요한 DELETE·INSERT가 생기지 않게 한다
    public void changeCategories(Set<PolicyCategory> next) {
        if (!categories.equals(next)) {
            categories.clear();
            categories.addAll(next);
        }
    }
}
