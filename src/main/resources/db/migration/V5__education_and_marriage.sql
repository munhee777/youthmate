-- 프로필 학력·혼인(선택 입력). 값은 PROVIDED일 때만 둔다
ALTER TABLE user_profiles
    ADD COLUMN education_status VARCHAR(20) NOT NULL DEFAULT 'NOT_ANSWERED',
    ADD COLUMN education_level  VARCHAR(30),
    ADD COLUMN marriage_status  VARCHAR(20) NOT NULL DEFAULT 'NOT_ANSWERED',
    ADD COLUMN marriage         VARCHAR(20);

ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_education CHECK (
    education_status IN ('NOT_ANSWERED', 'PROVIDED', 'UNKNOWN', 'DECLINED')
    AND ((education_status = 'PROVIDED'
            AND education_level IS NOT NULL
            AND education_level IN ('BELOW_HIGH_SCHOOL', 'HIGH_SCHOOL_ENROLLED', 'HIGH_SCHOOL_GRADUATING',
                                    'HIGH_SCHOOL_GRADUATE', 'UNIVERSITY_ENROLLED', 'UNIVERSITY_GRADUATING',
                                    'UNIVERSITY_GRADUATE', 'GRADUATE_SCHOOL', 'OTHER'))
        OR (education_status <> 'PROVIDED' AND education_level IS NULL)));

ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_marriage CHECK (
    marriage_status IN ('NOT_ANSWERED', 'PROVIDED', 'UNKNOWN', 'DECLINED')
    AND ((marriage_status = 'PROVIDED'
            AND marriage IS NOT NULL
            AND marriage IN ('SINGLE', 'MARRIED', 'OTHER'))
        OR (marriage_status <> 'PROVIDED' AND marriage IS NULL)));

-- 코드 목록 속성: 취업 상태처럼 IN만 허용하고 값은 eligibility_condition_values에 둔다
ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_attribute;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_attribute CHECK (attribute_code IN
    ('AGE', 'EMPLOYMENT_STATUS', 'EDUCATION_LEVEL', 'MARITAL_STATUS', 'PERSONAL_ANNUAL_INCOME',
     'HOUSEHOLD_ANNUAL_INCOME', 'HOUSEHOLD_SIZE', 'OTHER'));

ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_attribute_operator;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_attribute_operator CHECK (
    (attribute_code IN ('EMPLOYMENT_STATUS', 'EDUCATION_LEVEL', 'MARITAL_STATUS')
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
