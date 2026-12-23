package com.youthmate.domain.user.service;

import com.youthmate.domain.region.service.RegionService;
import com.youthmate.domain.user.dto.ProfileRequest;
import com.youthmate.domain.user.dto.ProfileResponse;
import com.youthmate.domain.user.entity.ChoiceAnswer;
import com.youthmate.domain.user.entity.ExtrasAnswer;
import com.youthmate.domain.user.entity.IncomeAnswer;
import com.youthmate.domain.user.entity.ProfileData;
import com.youthmate.domain.user.entity.SizeAnswer;
import com.youthmate.domain.user.entity.User;
import com.youthmate.domain.user.entity.UserProfile;
import com.youthmate.domain.user.repository.UserProfileQueryMapper;
import com.youthmate.domain.user.repository.UserProfileRepository;
import com.youthmate.domain.user.repository.UserRepository;
import com.youthmate.global.exception.BusinessException;
import com.youthmate.global.exception.ErrorCode;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private static final int MIN_AGE = 14;
    private static final LocalDate MIN_BIRTH_DATE = LocalDate.of(1900, 1, 1);
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final UserProfileQueryMapper profileQueryMapper;
    private final RegionService regionService;

    @Transactional
    public ProfileResponse save(long userId, ProfileRequest request) {
        // 첫 저장이 겹쳐도 프로필이 두 번 생기지 않도록 직렬화
        User user = userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        validateBirthDate(request.dateOfBirth());
        ProfileData data = new ProfileData(
                request.dateOfBirth(),
                regionService.getSigunguId(request.residenceRegionCode()),
                request.employmentStatus(),
                toIncome(request.personalIncome()),
                toIncome(request.householdIncome()),
                toSize(request.householdSize()),
                request.education() == null ? ChoiceAnswer.notAnswered()
                        : new ChoiceAnswer<>(request.education().status(), request.education().level()),
                request.marriage() == null ? ChoiceAnswer.notAnswered()
                        : new ChoiceAnswer<>(request.marriage().status(), request.marriage().value()),
                request.gender() == null ? ChoiceAnswer.notAnswered()
                        : new ChoiceAnswer<>(request.gender().status(), request.gender().value()),
                request.employmentExtras() == null ? ExtrasAnswer.notAnswered()
                        : new ExtrasAnswer<>(request.employmentExtras().status(), request.employmentExtras().values()),
                request.specialTargets() == null ? ExtrasAnswer.notAnswered()
                        : new ExtrasAnswer<>(request.specialTargets().status(), request.specialTargets().values()));
        if (!data.isConsistent()) {
            throw new BusinessException(ErrorCode.INVALID_PROFILE_ANSWER);
        }

        profileRepository.findById(userId).ifPresentOrElse(
                profile -> profile.update(data),
                () -> profileRepository.save(UserProfile.create(user, data)));
        profileRepository.flush();  // 아래 MyBatis 조회가 방금 쓴 값을 보도록
        return find(userId);
    }

    @Transactional(readOnly = true)
    public ProfileResponse find(long userId) {
        return profileQueryMapper.findByUserId(userId)
                .map(ProfileResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROFILE_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public boolean exists(long userId) {
        return profileRepository.existsById(userId);
    }

    private static void validateBirthDate(LocalDate dateOfBirth) {
        LocalDate today = LocalDate.now(KOREA);
        if (dateOfBirth.isBefore(MIN_BIRTH_DATE) || dateOfBirth.isAfter(today)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (Period.between(dateOfBirth, today).getYears() < MIN_AGE) {
            throw new BusinessException(ErrorCode.UNDER_AGE);
        }
    }

    private static IncomeAnswer toIncome(ProfileRequest.Income income) {
        return income == null ? IncomeAnswer.NOT_ANSWERED
                : new IncomeAnswer(income.status(), income.annualGrossIncome(), income.referenceYear());
    }

    private static SizeAnswer toSize(ProfileRequest.Size size) {
        return size == null ? SizeAnswer.NOT_ANSWERED : new SizeAnswer(size.status(), size.size());
    }
}
