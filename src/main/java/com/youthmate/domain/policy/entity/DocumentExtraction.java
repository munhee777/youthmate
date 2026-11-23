package com.youthmate.domain.policy.entity;

import com.youthmate.domain.policy.enums.ExtractionStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "document_extractions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentExtraction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String textHash;

    @Enumerated(EnumType.STRING)
    private ExtractionStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    private String items;

    private String model;

    @CreationTimestamp
    private Instant createdAt;

    public static DocumentExtraction of(String textHash, ExtractionStatus status, String items, String model) {
        DocumentExtraction e = new DocumentExtraction();
        e.textHash = textHash;
        e.status = status;
        e.items = items;
        e.model = model;
        return e;
    }
}
