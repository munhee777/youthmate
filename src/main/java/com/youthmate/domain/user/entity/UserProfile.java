package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "user_profiles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserProfile {

    @Id
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private LocalDate dateOfBirth;

    // region 모듈은 ID로만 참조
    private Long residenceRegionId;

    @Enumerated(EnumType.STRING)
    private EmploymentStatus employmentStatus;

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus personalIncomeStatus = ProfileInputStatus.NOT_ANSWERED;

    private Long personalAnnualGrossIncome;

    private Integer personalIncomeReferenceYear;

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus householdIncomeStatus = ProfileInputStatus.NOT_ANSWERED;

    private Long householdAnnualGrossIncome;

    private Integer householdIncomeReferenceYear;

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus householdSizeStatus = ProfileInputStatus.NOT_ANSWERED;

    private Integer householdSize;

    private int profileRevision = 1;

    @UpdateTimestamp
    private Instant updatedAt;

    private UserProfile(User user, LocalDate dateOfBirth, Long residenceRegionId,
                        EmploymentStatus employmentStatus) {
        this.user = user;
        this.dateOfBirth = dateOfBirth;
        this.residenceRegionId = residenceRegionId;
        this.employmentStatus = employmentStatus;
    }

    public static UserProfile create(User user, LocalDate dateOfBirth, Long residenceRegionId,
                                     EmploymentStatus employmentStatus) {
        return new UserProfile(user, dateOfBirth, residenceRegionId, employmentStatus);
    }
}
