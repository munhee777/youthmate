-- 특화 대상 해당 항목(중소기업 재직·군 복무 중). 입력 상태가 PROVIDED면 답한 것이고, 고른 항목이 없으면 "해당 없음"이다.
-- 기존 사용자는 모두 NOT_ANSWERED
ALTER TABLE user_profiles
    ADD COLUMN special_targets_status VARCHAR(20) NOT NULL DEFAULT 'NOT_ANSWERED';

ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_special_targets_status CHECK (
    special_targets_status IN ('NOT_ANSWERED', 'PROVIDED', 'UNKNOWN', 'DECLINED'));

-- 행은 입력 상태가 PROVIDED일 때만 둔다(서비스 코드에서 보장)
CREATE TABLE user_profile_special_targets (
    user_id     BIGINT      NOT NULL REFERENCES user_profiles (user_id) ON DELETE CASCADE,
    target_code VARCHAR(30) NOT NULL,
    PRIMARY KEY (user_id, target_code),
    CONSTRAINT ck_special_target_code CHECK (target_code IN ('SME_EMPLOYEE', 'SOLDIER'))
);

-- 코드 목록 속성: 취업 상태·학력·혼인·성별처럼 IN만 허용하고 값은 eligibility_condition_values에 둔다
ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_attribute;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_attribute CHECK (attribute_code IN
    ('AGE', 'EMPLOYMENT_STATUS', 'EDUCATION_LEVEL', 'MARITAL_STATUS', 'GENDER', 'SPECIAL_TARGET',
     'PERSONAL_ANNUAL_INCOME', 'HOUSEHOLD_ANNUAL_INCOME', 'HOUSEHOLD_SIZE', 'OTHER'));

ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_attribute_operator;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_attribute_operator CHECK (
    (attribute_code IN ('EMPLOYMENT_STATUS', 'EDUCATION_LEVEL', 'MARITAL_STATUS', 'GENDER', 'SPECIAL_TARGET')
        AND comparison_operator IS NOT NULL
        AND comparison_operator = 'IN')
    OR (attribute_code IN ('AGE', 'PERSONAL_ANNUAL_INCOME',
                           'HOUSEHOLD_ANNUAL_INCOME', 'HOUSEHOLD_SIZE')
        AND comparison_operator IS NOT NULL
        AND comparison_operator IN ('EQ', 'GTE', 'LTE', 'BETWEEN'))
    OR (attribute_code = 'OTHER'
        AND comparison_operator IS NULL
        AND manual_review_required
        AND source_excerpt IS NOT NULL));
