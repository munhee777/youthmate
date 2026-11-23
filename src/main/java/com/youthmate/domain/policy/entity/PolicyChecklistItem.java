package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.ChecklistItemType;
import jakarta.persistence.Column;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "policy_checklist_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PolicyChecklistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "policy_version_id")
    private PolicyVersion policyVersion;

    @Enumerated(EnumType.STRING)
    private ChecklistItemType itemType;

    private String title;

    private String description;

    @Column(name = "is_required")
    private boolean required;

    private int sortOrder;

    PolicyChecklistItem(PolicyVersion policyVersion, Spec spec, int sortOrder) {
        this.policyVersion = policyVersion;
        this.itemType = spec.type();
        this.title = spec.title();
        this.description = spec.description();
        this.required = spec.required();
        this.sortOrder = sortOrder;
    }

    public record Spec(ChecklistItemType type, String title, String description, boolean required) {

        public Spec(ChecklistItemType type, String title, String description) {
            this(type, title, description, true);
        }

        // required 추가 전 해시와 같게 유지해 기존 정책 전체가 새 버전이 되지 않게 한다
        public String hashKey() {
            String legacy = "Spec[type=" + type + ", title=" + title + ", description=" + description + "]";
            return required ? legacy : legacy + "[optional]";
        }
    }
}
