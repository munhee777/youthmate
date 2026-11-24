-- 온통청년 수집기가 버전↔출처 연결을 만들지 않아 비어 있던 행을 채운다.
-- 지금은 정책마다 온통청년 출처가 하나뿐이므로 같은 정책의 출처를 주 출처로 연결한다.
INSERT INTO policy_version_sources (policy_version_id, policy_source_id, is_primary)
SELECT v.id, s.id, true
FROM policy_versions v
         JOIN policy_sources s ON s.policy_id = v.policy_id AND s.source_code = 'YOUTH_CENTER'
WHERE NOT EXISTS (SELECT 1 FROM policy_version_sources pvs WHERE pvs.policy_version_id = v.id);
