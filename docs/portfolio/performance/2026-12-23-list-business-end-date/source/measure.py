# 정책 목록 쿼리에 사업 종료일 컬럼을 넣고 뺀 실행 시간을 번갈아 잰다(읽기 전용)
import re
import statistics
import subprocess

COLUMN = """, (SELECT CASE WHEN s.raw_payload ->> 'bizPrdEndYmd' ~ '^[0-9]{8}$' AND pg_input_is_valid(s.raw_payload ->> 'bizPrdEndYmd', 'date')
    THEN (s.raw_payload ->> 'bizPrdEndYmd')::date END
  FROM policy_version_sources pvs JOIN policy_sources s ON s.id = pvs.policy_source_id
  WHERE pvs.policy_version_id = cv.id AND pvs.is_primary AND cv.application_period_type = 'ALWAYS_OPEN')"""
QUERY = """EXPLAIN (ANALYZE, SUMMARY)
WITH latest AS (SELECT DISTINCT ON (v.policy_id) v.* FROM policy_versions v JOIN policies p ON p.id = v.policy_id
    WHERE p.archived_at IS NULL ORDER BY v.policy_id, v.version_no DESC),
cv AS (SELECT l.*, CASE WHEN application_period_type = 'ALWAYS_OPEN' THEN 0 WHEN application_period_type = 'TO_BE_ANNOUNCED' THEN 2
    WHEN application_period_type = 'CLOSED' THEN 3 WHEN current_date < application_start_date THEN 1
    WHEN current_date > application_end_date THEN 3 ELSE 0 END AS status FROM latest l)
SELECT cv.policy_id, cv.title{column} FROM cv WHERE status < 3
ORDER BY status, application_end_date NULLS LAST, policy_id LIMIT 20 OFFSET {offset};
"""
CASES = [("1페이지", 0), ("61페이지", 1200)]
ROUNDS = 20

print("정책 목록 쿼리 EXPLAIN ANALYZE 실행 시간, 전후를 번갈아", ROUNDS, "번씩")
for run in (1, 2):
    sql = "".join(QUERY.format(column=c, offset=o) for _ in range(ROUNDS) for _, o in CASES for c in ("", COLUMN))
    out = subprocess.run(["docker", "--context", "colima-youthmate", "exec", "-i", "youthmate-postgres", "sh", "-c",
                          'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d youthmate -At'],
                         input=sql, capture_output=True, text=True, check=True).stdout
    times = [float(t) for t in re.findall(r"Execution Time: ([\d.]+)", out)]
    assert len(times) == ROUNDS * 4
    for i, (name, _) in enumerate(CASES):
        before, after = times[i * 2::4], times[i * 2 + 1::4]
        print(f"{run}회차 {name}: 종료일 없음 중앙값 {statistics.median(before):.1f}ms (최대 {max(before):.1f}), "
              f"종료일 포함 중앙값 {statistics.median(after):.1f}ms (최대 {max(after):.1f})")
