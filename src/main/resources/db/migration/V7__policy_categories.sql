CREATE TABLE policy_categories (
    policy_id     BIGINT      NOT NULL,
    category_code VARCHAR(30) NOT NULL,
    CONSTRAINT pk_policy_categories PRIMARY KEY (policy_id, category_code),
    CONSTRAINT fk_policy_categories_policy
        FOREIGN KEY (policy_id) REFERENCES policies (id),
    CONSTRAINT ck_policy_categories_code CHECK (category_code IN
        ('JOB', 'HOUSING', 'EDUCATION', 'WELFARE_CULTURE', 'PARTICIPATION'))
);

CREATE INDEX idx_policy_categories_code ON policy_categories (category_code);

-- 온통청년 원본 대분류(lclsfNm)로 기존 정책을 채운다. 이후에는 수집할 때마다 다시 맞춘다
INSERT INTO policy_categories (policy_id, category_code)
SELECT DISTINCT s.policy_id,
       CASE trim(token)
           WHEN '일자리' THEN 'JOB'
           WHEN '주거' THEN 'HOUSING'
           WHEN '교육' THEN 'EDUCATION'
           WHEN '교육･직업훈련' THEN 'EDUCATION'
           WHEN '복지문화' THEN 'WELFARE_CULTURE'
           WHEN '금융･복지･문화' THEN 'WELFARE_CULTURE'
           WHEN '참여권리' THEN 'PARTICIPATION'
           WHEN '참여･기반' THEN 'PARTICIPATION'
       END
FROM policy_sources s
         CROSS JOIN LATERAL unnest(string_to_array(s.raw_payload ->> 'lclsfNm', ',')) AS token
WHERE s.source_code = 'YOUTH_CENTER'
  AND trim(token) IN ('일자리', '주거', '교육', '교육･직업훈련', '복지문화', '금융･복지･문화', '참여권리', '참여･기반');
