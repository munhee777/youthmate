-- 개발용 정책 시드 (로컬 전용, 운영 DB에 넣지 않음)
-- 실행: docker exec -i youthmate-postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d youthmate' < scripts/dev-seed/policies.sql
-- 기준: 2026-11-18 공식 출처 확인. 일부 조건은 단순화했고 불확실한 부분은 OTHER(확인 필요)로 둠

BEGIN;

CREATE TEMP TABLE seed_policy_ids ON COMMIT DROP AS
SELECT policy_id FROM policy_sources
WHERE source_code = 'MANUAL' AND external_policy_id LIKE 'seed-%';

DELETE FROM eligibility_condition_values WHERE condition_id IN (
    SELECT c.id FROM eligibility_conditions c
    JOIN eligibility_rule_groups g ON g.id = c.group_id
    JOIN policy_versions v ON v.id = g.policy_version_id
    WHERE v.policy_id IN (SELECT policy_id FROM seed_policy_ids));
DELETE FROM eligibility_conditions WHERE group_id IN (
    SELECT g.id FROM eligibility_rule_groups g
    JOIN policy_versions v ON v.id = g.policy_version_id
    WHERE v.policy_id IN (SELECT policy_id FROM seed_policy_ids));
DELETE FROM eligibility_rule_groups WHERE policy_version_id IN (
    SELECT id FROM policy_versions WHERE policy_id IN (SELECT policy_id FROM seed_policy_ids));
DELETE FROM policy_version_region_targets WHERE policy_version_id IN (
    SELECT id FROM policy_versions WHERE policy_id IN (SELECT policy_id FROM seed_policy_ids));
DELETE FROM policy_version_sources WHERE policy_version_id IN (
    SELECT id FROM policy_versions WHERE policy_id IN (SELECT policy_id FROM seed_policy_ids));
DELETE FROM policy_sources WHERE policy_id IN (SELECT policy_id FROM seed_policy_ids);
DELETE FROM policy_versions WHERE policy_id IN (SELECT policy_id FROM seed_policy_ids);
DELETE FROM policies WHERE id IN (SELECT policy_id FROM seed_policy_ids);

CREATE FUNCTION pg_temp.seed_policy(
    p_external_id TEXT, p_title TEXT, p_description TEXT, p_support TEXT, p_agency TEXT,
    p_region_scope TEXT, p_region_codes TEXT[],
    p_period_type TEXT, p_start DATE, p_end DATE,
    p_method TEXT, p_url TEXT, p_source_url TEXT) RETURNS BIGINT AS $$
DECLARE
    v_policy BIGINT;
    v_version BIGINT;
    v_source BIGINT;
BEGIN
    INSERT INTO policies DEFAULT VALUES RETURNING id INTO v_policy;
    INSERT INTO policy_versions (policy_id, version_no, title, description, support_content, agency_name,
                                 region_scope_type, application_period_type, application_start_date,
                                 application_end_date, application_method, application_url)
    VALUES (v_policy, 1, p_title, p_description, p_support, p_agency,
            p_region_scope, p_period_type, p_start, p_end, p_method, p_url)
    RETURNING id INTO v_version;
    INSERT INTO policy_sources (policy_id, source_code, external_policy_id, source_url, last_checked_at)
    VALUES (v_policy, 'MANUAL', p_external_id, p_source_url, TIMESTAMPTZ '2026-11-18 00:00:00+09')
    RETURNING id INTO v_source;
    INSERT INTO policy_version_sources (policy_version_id, policy_source_id, is_primary)
    VALUES (v_version, v_source, true);
    INSERT INTO policy_version_region_targets (policy_version_id, region_id)
    SELECT v_version, id FROM regions WHERE code = ANY (COALESCE(p_region_codes, ARRAY[]::TEXT[]));
    RETURN v_version;
END $$ LANGUAGE plpgsql;

CREATE FUNCTION pg_temp.seed_group(p_version BIGINT, p_parent BIGINT, p_operator TEXT, p_order INT)
    RETURNS BIGINT AS $$
    INSERT INTO eligibility_rule_groups (policy_version_id, parent_group_id, logical_operator, sort_order)
    VALUES (p_version, p_parent, p_operator, p_order) RETURNING id;
$$ LANGUAGE sql;

CREATE FUNCTION pg_temp.seed_age(p_group BIGINT, p_min INT, p_max INT, p_order INT) RETURNS VOID AS $$
    INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, value_number,
                                        value_number_upper, reference_date_rule, sort_order)
    VALUES (p_group, 'AGE', CASE WHEN p_min = p_max THEN 'EQ' ELSE 'BETWEEN' END, p_min,
            CASE WHEN p_min = p_max THEN NULL ELSE p_max END, 'EVALUATION_DATE', p_order);
$$ LANGUAGE sql;

CREATE FUNCTION pg_temp.seed_income_max(p_group BIGINT, p_attribute TEXT, p_max BIGINT, p_order INT)
    RETURNS VOID AS $$
    INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, value_number, sort_order)
    VALUES (p_group, p_attribute, 'LTE', p_max, p_order);
$$ LANGUAGE sql;

CREATE FUNCTION pg_temp.seed_employment(p_group BIGINT, p_codes TEXT[], p_order INT) RETURNS VOID AS $$
DECLARE
    v_condition BIGINT;
BEGIN
    INSERT INTO eligibility_conditions (group_id, attribute_code, comparison_operator, sort_order)
    VALUES (p_group, 'EMPLOYMENT_STATUS', 'IN', p_order) RETURNING id INTO v_condition;
    INSERT INTO eligibility_condition_values (condition_id, value_code)
    SELECT v_condition, unnest(p_codes);
END $$ LANGUAGE plpgsql;

CREATE FUNCTION pg_temp.seed_other(p_group BIGINT, p_excerpt TEXT, p_order INT) RETURNS VOID AS $$
    INSERT INTO eligibility_conditions (group_id, attribute_code, source_excerpt, manual_review_required, sort_order)
    VALUES (p_group, 'OTHER', p_excerpt, true, p_order);
$$ LANGUAGE sql;

DO $$
DECLARE
    v BIGINT;
    root BIGINT;
    alt BIGINT;
BEGIN
    -- seed-001 국민취업지원제도 II유형(청년)
    v := pg_temp.seed_policy('seed-001', '국민취업지원제도 II유형(청년)',
        '취업을 원하는 청년에게 취업지원서비스와 취업활동비용을 지원합니다. 청년은 소득과 관계없이 II유형 참여가 가능합니다.',
        '취업활동계획 수립, 직업훈련·일경험 등 취업지원서비스와 단계별 취업활동비용 지원',
        '고용노동부', 'NATIONWIDE', NULL, 'ALWAYS_OPEN', NULL, NULL,
        '고용24 온라인 신청 후 거주지 관할 고용센터 상담', 'https://www.work24.go.kr',
        'https://www.gov.kr/portal/rcvfvrSvc/dtlEx/149200005007');
    root := pg_temp.seed_group(v, NULL, 'AND', 0);
    PERFORM pg_temp.seed_age(root, 15, 34, 0);
    alt := pg_temp.seed_group(v, root, 'OR', 1);
    PERFORM pg_temp.seed_employment(alt, ARRAY['JOB_SEEKING'], 0);
    PERFORM pg_temp.seed_other(alt, '구직자 대상. 졸업예정자·단시간 근로자 등은 고용센터에서 참여 가능 여부 확인', 1);

    -- seed-002 청년미래적금(일반형)
    v := pg_temp.seed_policy('seed-002', '청년미래적금(일반형)',
        '청년이 매월 저축하면 정부가 기여금을 더해 주는 3년 만기 자산형성 적금입니다.',
        '납입액에 대한 정부기여금 매칭과 이자소득 비과세',
        '금융위원회·서민금융진흥원', 'NATIONWIDE', NULL, 'FIXED_PERIOD', DATE '2026-10-07', DATE '2026-10-16',
        '취급 은행 앱에서 가입 신청 후 소득·가구 심사', 'https://www.kinfa.or.kr/financialProduct/youthFutureSavings.do',
        'https://fsc.go.kr/no010101/87726');
    root := pg_temp.seed_group(v, NULL, 'AND', 0);
    PERFORM pg_temp.seed_age(root, 19, 34, 0);
    PERFORM pg_temp.seed_income_max(root, 'PERSONAL_ANNUAL_INCOME', 75000000, 1);
    PERFORM pg_temp.seed_other(root, '가구 중위소득 200% 이하. 소상공인(연매출 3억 이하)·종합소득 기준, 병역 기간 연령 제외는 공고 확인', 2);

    -- seed-003 서울 청년수당
    v := pg_temp.seed_policy('seed-003', '서울 청년수당',
        '서울에 사는 미취업 청년에게 구직활동비와 성장·취업 프로그램을 지원합니다(생애 1회).',
        '월 50만 원, 최대 6개월 구직활동비 및 진로·취업 프로그램',
        '서울특별시', 'INCLUDED_REGIONS', ARRAY['1100000000'], 'FIXED_PERIOD', DATE '2026-03-06', DATE '2026-03-13',
        '청년몽땅정보통에서 온라인 신청', 'https://youth.seoul.go.kr',
        'https://mediahub.seoul.go.kr/archives/2017342');
    root := pg_temp.seed_group(v, NULL, 'AND', 0);
    PERFORM pg_temp.seed_age(root, 19, 34, 0);
    alt := pg_temp.seed_group(v, root, 'OR', 1);
    PERFORM pg_temp.seed_employment(alt, ARRAY['JOB_SEEKING'], 0);
    PERFORM pg_temp.seed_other(alt, '미취업 청년(단기근로자 포함). 재직 중이면 단기근로 해당 여부 확인. 재학·휴학생 제외', 1);
    PERFORM pg_temp.seed_other(root, '중위소득 150% 이하(건강보험료 부과액 기준). 제대군인은 복무기간에 따라 최대 3년 연장', 2);

    -- seed-004 경기도 청년기본소득
    v := pg_temp.seed_policy('seed-004', '경기도 청년기본소득',
        '경기도에 사는 만 24세 청년에게 소득·취업 여부와 관계없이 지역화폐를 지급합니다.',
        '분기별 25만 원, 연 최대 100만 원(지역화폐)',
        '경기도', 'INCLUDED_REGIONS', ARRAY['4100000000'], 'TO_BE_ANNOUNCED', NULL, NULL,
        '잡아바 어플라이에서 분기별 온라인 신청', 'https://apply.jobaba.net',
        'https://www.guri.go.kr/youth/contents.do?key=5423');
    root := pg_temp.seed_group(v, NULL, 'AND', 0);
    PERFORM pg_temp.seed_age(root, 24, 24, 0);
    PERFORM pg_temp.seed_other(root, '신청일 현재 경기도 주민등록 및 거주 기간 요건(분기별 공고 확인)', 1);

    -- seed-005 청년전용 버팀목전세자금
    v := pg_temp.seed_policy('seed-005', '청년전용 버팀목전세자금',
        '무주택 청년 세대주의 전세보증금 마련을 위한 주택도시기금 저금리 대출입니다.',
        '임차보증금의 80% 이내 저금리 전세자금 대출',
        '국토교통부(주택도시기금)', 'NATIONWIDE', NULL, 'ALWAYS_OPEN', NULL, NULL,
        '수탁은행 방문 또는 기금e든든에서 신청', 'https://nhuf.molit.go.kr',
        'https://nhuf.molit.go.kr/FP/FP05/FP0502/FP05020303.jsp');
    root := pg_temp.seed_group(v, NULL, 'AND', 0);
    PERFORM pg_temp.seed_age(root, 19, 34, 0);
    PERFORM pg_temp.seed_income_max(root, 'PERSONAL_ANNUAL_INCOME', 50000000, 1);
    PERFORM pg_temp.seed_other(root, '무주택 세대주(예비 세대주 포함). 기혼이면 부부합산 연소득 5천만 원 이하. 순자산가액 3.45억 원 이하', 2);

    -- seed-006 청년월세 지원
    v := pg_temp.seed_policy('seed-006', '청년월세 지원',
        '부모와 따로 사는 무주택 청년에게 월세를 지원합니다.',
        '월 최대 20만 원, 1인당 최대 24회',
        '국토교통부', 'NATIONWIDE', NULL, 'FIXED_PERIOD', DATE '2026-03-30', DATE '2026-05-29',
        '복지로 온라인 또는 주소지 행정복지센터 신청', 'https://www.bokjiro.go.kr',
        'https://blog.bokjiro.go.kr/1828');
    root := pg_temp.seed_group(v, NULL, 'AND', 0);
    PERFORM pg_temp.seed_age(root, 19, 34, 0);
    PERFORM pg_temp.seed_other(root, '부모와 별도 거주하는 무주택 청년', 1);
    PERFORM pg_temp.seed_other(root, '청년가구 기준 중위소득 60% 이하, 총재산 1억 2,200만 원 이하', 2);
    PERFORM pg_temp.seed_other(root, '원가구 기준 중위소득 100% 이하, 총재산 4억 7,000만 원 이하(만 30세 이상·혼인 등 별도 가구 인정 시 미적용)', 3);
END $$;

COMMIT;
