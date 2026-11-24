package com.youthmate.domain.application.draft;

import com.youthmate.domain.application.draft.DraftInput.Field;
import com.youthmate.domain.user.dto.ProfileResponse;
import com.youthmate.domain.user.enums.EducationLevel;
import com.youthmate.domain.user.enums.EmploymentStatus;
import com.youthmate.domain.user.enums.Marriage;
import com.youthmate.domain.user.enums.ProfileInputStatus;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// 프로필에서 OpenAI로 보낼 항목만 고른다. 생년월일 원본 대신 만 나이, 소득은 1천만 원 단위 구간으로 보낸다
public final class ApplicantFields {

    private static final long BAND = 10_000_000L;

    private static final Map<EmploymentStatus, String> EMPLOYMENT = Map.of(
            EmploymentStatus.EMPLOYED, "재직 중", EmploymentStatus.JOB_SEEKING, "구직 중",
            EmploymentStatus.STUDENT, "학생", EmploymentStatus.SELF_EMPLOYED, "자영업",
            EmploymentStatus.OTHER, "기타", EmploymentStatus.UNKNOWN, "모름");

    private static final Map<EducationLevel, String> EDUCATION = Map.of(
            EducationLevel.BELOW_HIGH_SCHOOL, "고졸 미만", EducationLevel.HIGH_SCHOOL_ENROLLED, "고교 재학",
            EducationLevel.HIGH_SCHOOL_GRADUATING, "고교 졸업 예정", EducationLevel.HIGH_SCHOOL_GRADUATE, "고교 졸업",
            EducationLevel.UNIVERSITY_ENROLLED, "대학 재학", EducationLevel.UNIVERSITY_GRADUATING, "대학 졸업 예정",
            EducationLevel.UNIVERSITY_GRADUATE, "대학 졸업", EducationLevel.GRADUATE_SCHOOL, "대학원",
            EducationLevel.OTHER, "기타");

    private static final Map<Marriage, String> MARRIAGE = Map.of(
            Marriage.SINGLE, "미혼", Marriage.MARRIED, "기혼", Marriage.OTHER, "기타");

    private ApplicantFields() {
    }

    public static List<Field> of(ProfileResponse p, LocalDate today) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("만 나이", Period.between(p.dateOfBirth(), today).getYears() + "세"));
        ProfileResponse.Region r = p.residenceRegion();
        fields.add(new Field("사는 곳", r.sidoName().equals(r.sigunguName()) ? r.sidoName() : r.sidoName() + " " + r.sigunguName()));
        fields.add(new Field("취업 상태", EMPLOYMENT.get(p.employmentStatus())));
        if (p.education().status() == ProfileInputStatus.PROVIDED) {
            fields.add(new Field("학력", EDUCATION.get(p.education().level())));
        }
        if (p.marriage().status() == ProfileInputStatus.PROVIDED) {
            fields.add(new Field("혼인", MARRIAGE.get(p.marriage().value())));
        }
        ProfileResponse.Income income = p.personalIncome();
        if (income.status() == ProfileInputStatus.PROVIDED) {
            fields.add(new Field("개인 연소득(세전)", incomeBand(income.annualGrossIncome()) + " (" + income.referenceYear() + "년 기준)"));
        }
        return fields;
    }

    static String incomeBand(long income) {
        long lower = income / BAND * 1_000;
        if (lower == 0) {
            return "1,000만 원 미만";
        }
        return String.format("%,d만~%,d만 원", lower, lower + 1_000);
    }
}
