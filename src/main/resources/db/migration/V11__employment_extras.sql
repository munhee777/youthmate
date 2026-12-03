-- 취업 상태 추가 해당 항목(프리랜서·일용·단기근로·(예비)창업·영농). 대표 상태(employment_status)는 그대로 둔다.
-- 입력 상태가 PROVIDED면 답한 것이고, 고른 항목이 없으면 "해당 없음"이다. 기존 사용자는 모두 NOT_ANSWERED
ALTER TABLE user_profiles
    ADD COLUMN employment_extras_status VARCHAR(20) NOT NULL DEFAULT 'NOT_ANSWERED';

ALTER TABLE user_profiles ADD CONSTRAINT ck_user_profiles_employment_extras_status CHECK (
    employment_extras_status IN ('NOT_ANSWERED', 'PROVIDED', 'UNKNOWN', 'DECLINED'));

-- 행은 입력 상태가 PROVIDED일 때만 둔다(서비스 코드에서 보장)
CREATE TABLE user_profile_employment_extras (
    user_id    BIGINT      NOT NULL REFERENCES user_profiles (user_id) ON DELETE CASCADE,
    extra_code VARCHAR(30) NOT NULL,
    PRIMARY KEY (user_id, extra_code),
    CONSTRAINT ck_employment_extra_code CHECK (extra_code IN
        ('FREELANCER', 'DAILY_WORKER', 'SHORT_TERM_WORKER', 'FOUNDER', 'FARMER'))
);
