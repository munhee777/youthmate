-- 추가 출처가 주 출처의 현재 버전과 다른지 표시한다. 버전 밖에 두어 값이 바뀌어도 새 버전이 생기지 않는다.
ALTER TABLE policy_sources
    ADD COLUMN age_conflict    BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN period_conflict BOOLEAN NOT NULL DEFAULT false;
