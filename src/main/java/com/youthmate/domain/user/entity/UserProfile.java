package com.youthmate.domain.user.entity;

import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentExtra;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Gender;
import com.youthmate.domain.user.enums.Marriage;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import com.youthmate.domain.user.enums.SpecialTarget;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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
import java.util.HashSet;
import java.util.Set;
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

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus educationStatus = ProfileInputStatus.NOT_ANSWERED;

    @Enumerated(EnumType.STRING)
    private EducationLevel educationLevel;

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus marriageStatus = ProfileInputStatus.NOT_ANSWERED;

    @Enumerated(EnumType.STRING)
    private Marriage marriage;

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus genderStatus = ProfileInputStatus.NOT_ANSWERED;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus employmentExtrasStatus = ProfileInputStatus.NOT_ANSWERED;

    @ElementCollection
    @CollectionTable(name = "user_profile_employment_extras", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "extra_code")
    @Enumerated(EnumType.STRING)
    private Set<EmploymentExtra> employmentExtras = new HashSet<>();

    @Enumerated(EnumType.STRING)
    private ProfileInputStatus specialTargetsStatus = ProfileInputStatus.NOT_ANSWERED;

    @ElementCollection
    @CollectionTable(name = "user_profile_special_targets", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "target_code")
    @Enumerated(EnumType.STRING)
    private Set<SpecialTarget> specialTargets = new HashSet<>();

    private int profileRevision = 1;

    @UpdateTimestamp
    private Instant updatedAt;

    public static UserProfile create(User user, ProfileData data) {
        UserProfile profile = new UserProfile();
        profile.user = user;
        profile.apply(data);
        return profile;
    }

    // 판정에 쓰는 값이 실제로 바뀐 경우에만 revision을 올린다
    public boolean update(ProfileData data) {
        if (data.equals(toData())) {
            return false;
        }
        apply(data);
        profileRevision++;
        return true;
    }

    public ProfileData toData() {
        return new ProfileData(dateOfBirth, residenceRegionId, employmentStatus,
                new IncomeAnswer(personalIncomeStatus, personalAnnualGrossIncome, personalIncomeReferenceYear),
                new IncomeAnswer(householdIncomeStatus, householdAnnualGrossIncome, householdIncomeReferenceYear),
                new SizeAnswer(householdSizeStatus, householdSize),
                new ChoiceAnswer<>(educationStatus, educationLevel),
                new ChoiceAnswer<>(marriageStatus, marriage),
                new ChoiceAnswer<>(genderStatus, gender),
                new ExtrasAnswer<>(employmentExtrasStatus, employmentExtras),
                new ExtrasAnswer<>(specialTargetsStatus, specialTargets));
    }

    private void apply(ProfileData data) {
        if (!data.isConsistent()) {
            throw new IllegalArgumentException("응답 상태와 입력값이 맞지 않습니다.");
        }
        dateOfBirth = data.dateOfBirth();
        residenceRegionId = data.residenceRegionId();
        employmentStatus = data.employmentStatus();
        personalIncomeStatus = data.personalIncome().status();
        personalAnnualGrossIncome = data.personalIncome().annualGrossIncome();
        personalIncomeReferenceYear = data.personalIncome().referenceYear();
        householdIncomeStatus = data.householdIncome().status();
        householdAnnualGrossIncome = data.householdIncome().annualGrossIncome();
        householdIncomeReferenceYear = data.householdIncome().referenceYear();
        householdSizeStatus = data.householdSize().status();
        householdSize = data.householdSize().size();
        educationStatus = data.education().status();
        educationLevel = data.education().value();
        marriageStatus = data.marriage().status();
        marriage = data.marriage().value();
        genderStatus = data.gender().status();
        gender = data.gender().value();
        employmentExtrasStatus = data.employmentExtras().status();
        employmentExtras.clear();
        employmentExtras.addAll(data.employmentExtras().values());
        specialTargetsStatus = data.specialTargets().status();
        specialTargets.clear();
        specialTargets.addAll(data.specialTargets().values());
    }
}
