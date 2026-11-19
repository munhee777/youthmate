-- 온통청년 수집: 최신 원본과 변경 감지 값
ALTER TABLE policy_sources
    ADD COLUMN raw_payload        JSONB,
    ADD COLUMN content_hash       VARCHAR(64),
    ADD COLUMN source_modified_at TIMESTAMPTZ;

-- 날짜 없이 마감으로만 오는 공고
ALTER TABLE policy_versions DROP CONSTRAINT ck_policy_versions_period_type;
ALTER TABLE policy_versions ADD CONSTRAINT ck_policy_versions_period_type CHECK (application_period_type IN
    ('FIXED_PERIOD', 'ALWAYS_OPEN', 'TO_BE_ANNOUNCED', 'CLOSED'));

-- 기준일을 모르는 나이 조건: 오늘 나이로 판정하되 경계 1년은 확인 필요
ALTER TABLE eligibility_conditions DROP CONSTRAINT ck_conditions_reference_date_rule;
ALTER TABLE eligibility_conditions ADD CONSTRAINT ck_conditions_reference_date_rule CHECK (
    (attribute_code = 'AGE'
        AND reference_date_rule IS NOT NULL
        AND reference_date_rule IN
            ('FIXED_DATE', 'APPLICATION_START_DATE', 'APPLICATION_END_DATE',
             'EVALUATION_DATE', 'EVALUATION_DATE_WITH_MARGIN', 'UNSPECIFIED'))
    OR (attribute_code <> 'AGE' AND reference_date_rule IS NULL));
