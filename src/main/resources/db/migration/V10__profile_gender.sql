-- 프로필 성별(선택 입력). 값은 PROVIDED일 때만 둔다
ALTER TABLE user_profiles
    ADD COLUMN gender_status VARCHAR(20) NOT NULL DEFAULT 'NOT_ANSWERED',
    ADD COLUMN gender        VARCHAR(20);

ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_gender CHECK (
    gender_status IN ('NOT_ANSWERED', 'PROVIDED', 'UNKNOWN', 'DECLINED')
    AND ((gender_status = 'PROVIDED'
            AND gender IS NOT NULL
            AND gender IN ('MALE', 'FEMALE'))
        OR (gender_status <> 'PROVIDED' AND gender IS NULL)));

-- 코드 목록 속성: 취업 상태·학력·혼인처럼 IN만 허용하고 값은 eligibility_condition_values에 둔다
ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_attribute;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_attribute CHECK (attribute_code IN
    ('AGE', 'EMPLOYMENT_STATUS', 'EDUCATION_LEVEL', 'MARITAL_STATUS', 'GENDER', 'PERSONAL_ANNUAL_INCOME',
     'HOUSEHOLD_ANNUAL_INCOME', 'HOUSEHOLD_SIZE', 'OTHER'));

ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_attribute_operator;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_attribute_operator CHECK (
    (attribute_code IN ('EMPLOYMENT_STATUS', 'EDUCATION_LEVEL', 'MARITAL_STATUS', 'GENDER')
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
