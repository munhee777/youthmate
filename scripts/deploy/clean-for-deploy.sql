-- 운영 DB로 옮길 사본에서 사용자 데이터와 개발용 시드를 지운다.
-- 실행: psql -v ON_ERROR_STOP=1 -d youthmate_deploy -f scripts/deploy/clean-for-deploy.sql

BEGIN;

-- 원본 DB에서 실행하는 실수를 막는다
DO $$
BEGIN
    IF current_database() <> 'youthmate_deploy' THEN
        RAISE EXCEPTION 'youthmate_deploy 사본에서만 실행한다 (현재: %)', current_database();
    END IF;
END $$;

-- 프로필·동의·신청·판정·관심 정책은 FK CASCADE로 함께 지워진다
DELETE FROM users;

CREATE TEMP TABLE seed_policy_ids ON COMMIT DROP AS
SELECT policy_id AS id FROM policy_sources WHERE source_code = 'MANUAL';
CREATE TEMP TABLE seed_version_ids ON COMMIT DROP AS
SELECT id FROM policy_versions WHERE policy_id IN (SELECT id FROM seed_policy_ids);
CREATE TEMP TABLE seed_group_ids ON COMMIT DROP AS
SELECT id FROM eligibility_rule_groups WHERE policy_version_id IN (SELECT id FROM seed_version_ids);

DELETE FROM eligibility_condition_values WHERE condition_id IN (
    SELECT id FROM eligibility_conditions WHERE group_id IN (SELECT id FROM seed_group_ids));
DELETE FROM eligibility_conditions WHERE group_id IN (SELECT id FROM seed_group_ids);
DELETE FROM eligibility_rule_groups WHERE id IN (SELECT id FROM seed_group_ids);
DELETE FROM policy_version_region_targets WHERE policy_version_id IN (SELECT id FROM seed_version_ids);
DELETE FROM policy_version_sources WHERE policy_version_id IN (SELECT id FROM seed_version_ids);
DELETE FROM policy_checklist_items WHERE policy_version_id IN (SELECT id FROM seed_version_ids);
DELETE FROM policy_categories WHERE policy_id IN (SELECT id FROM seed_policy_ids);
DELETE FROM policy_sources WHERE policy_id IN (SELECT id FROM seed_policy_ids);
DELETE FROM policy_versions WHERE id IN (SELECT id FROM seed_version_ids);
DELETE FROM policies WHERE id IN (SELECT id FROM seed_policy_ids);

COMMIT;
