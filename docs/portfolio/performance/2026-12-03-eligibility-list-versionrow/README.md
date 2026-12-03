# 판정 목록 3단계: VersionRow resultMap 명시 (2026-12-03)

![판정 목록 조회 시간 비교](chart.png)

## 문제
충돌 플래그 비용을 재측정하다가 `findCurrentVersions`(현재 버전 5,677행)가 **DB 실행은 약 8~11ms인데 앱에서는 45ms**임을 찾았다. 2단계에서 조건 조회를 고친 것과 같은 유형이다.

## 원인
`EligibilityQueryMapper.findCurrentVersions`는 `resultType`으로 `VersionRow` record를 받고 있었다. 설정 `arg-name-based-constructor-auto-mapping` 때문에 행마다 생성자 인자 이름을 찾아 매핑하는 비용이 들고, 정책 수만큼 행이 나오므로 정책이 늘수록 커진다.

## 해결
`versionRow` resultMap을 두고 `<constructor>`로 인자 순서와 타입을 명시했다. SQL과 자바 코드는 바꾸지 않았다.

## 결과
같은 기계 상태에서 변경 전 → 변경 후를 두 번 번갈아 측정했다(각 항목 5회 데운 뒤 10회 중앙값).

| 구간 | 변경 전 | 변경 후 |
|---|---|---|
| `findCurrentVersions` | 83 / 85ms | **23 / 23ms** (약 3.7배) |
| `list()` 전체 | 234 / 268ms | **188 / 183ms** (약 26% 감소) |
| `findConditions`·`findGroups`·`findValues`·`findTargets` | 변화 없음(측정 오차 안) | |
| JDBC 기준값 | 19 / 19ms | 20 / 21ms |

- **결과 동일성**: 프로필 3종 × 정책 5,677건의 결과별 개수와 정책별 결과 해시가 변경 전후 같았다(광진구·구직 `8cce22bb`, 고양시·재직 `72c0c0b2`, 부산 중구·학생 `a8c67d39`). 판정·조회 관련 테스트도 통과했다.
- 변경하지 않은 구간(조건·그룹·값·지역 대상)과 JDBC 기준값이 그대로라서, 줄어든 시간은 이 변경 때문이다.

## 측정에서 배운 것
- 측정 중 다른 작업이 겹쳐 시스템 부하가 4~6이었고 JDBC 기준값도 한가할 때(11ms)의 2배였다. 그래서 이전 기록과 절대값을 비교하지 않고, 같은 조건에서 번갈아 잰 변경 전·후만 비교했다. 줄어든 시간도 부하에 따라 달라지는 값이라 한가할 때는 더 작게 나올 수 있다.
- 같은 문제가 세 번째 나왔다(지역 대상 로딩, 조건 조회, 현재 버전 조회). 정책 수만큼 행이 나오는 조회는 처음부터 constructor resultMap으로 쓰는 것이 낫다.
- 앞선 재측정에서 "DB 시간 · 앱 시간"을 나란히 재 두었기 때문에 병목을 바로 찾을 수 있었다.

## 파일
- `chart.png` — 변경 전후 비교 차트(두 회차 평균). 원본 `source/chart.html`
- `measurements.txt` — 측정 출력 원문(구간별 시간, 결과 지문)
- `measurements.png` — 측정 로그 이미지
- `chart.json`, `source/` — 다시 그리기용. `python3 ../tools/render.py .`

환경: MacBook Air M2 8GB · PostgreSQL 17 + pgvector(Colima) · Java 21 · Spring Boot 4.1.2 · MyBatis 스타터 4.0.0
