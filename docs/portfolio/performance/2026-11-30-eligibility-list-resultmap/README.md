# 판정 목록 최적화 2단계: MyBatis resultMap 명시 (2026-11-30)

![판정 목록 조회 시간 비교](chart.png)

## 문제
정부24 수집으로 판정 대상 정책이 약 4,000건에서 5,414건으로 늘자, 내 판정 목록 API(`EligibilityService.list`)가 데운 상태 약 0.28초에서 0.42초로 느려졌다.

## 원인 찾기
앱 안에서 구간별로 시간을 쟀다(5회 데운 뒤 10회 실행한 중앙값).

| 구간 | 시간 |
|---|---|
| `findConditions` (조건 15,253행) | 약 230ms |
| `findGroups` (그룹 8,290행) | 약 60ms |
| `findCurrentVersions` | 약 56ms |
| `findValues`·`findTargets` | 약 28ms·13ms |

조건 조회를 세 층으로 나눠 비교했다.
- DB 실행 시간(EXPLAIN ANALYZE): **29ms**
- 같은 SQL·같은 IN 바인딩을 JDBC로 행만 읽기: **약 22~31ms**
- MyBatis 매퍼로 읽기: **약 221~230ms**

→ 약 200ms가 MyBatis 결과 매핑 비용이었다. 설정 `arg-name-based-constructor-auto-mapping`으로 record 생성자 인자를 이름으로 찾아 매핑하고 있었다.

## 해결
`EligibilityQueryMapper.xml`의 그룹·조건 조회를 `<constructor>` resultMap으로 바꿔 인자 순서와 타입을 명시했다. SQL과 자바 코드는 바꾸지 않았다.

## 결과

| 구간 | 변경 전 | 변경 후 |
|---|---|---|
| `list()` 전체 | 392 / 416ms | **196 / 190ms** |
| `findConditions` | 221 / 221ms | **40 / 40ms** |
| `findGroups` | 57 / 57ms | **23 / 22ms** |
| JDBC 기준값 | 23 / 21ms | 21 / 24ms |

(두 번 번갈아 측정한 각 회차의 중앙값)

- **결과 동일성**: 실제 DB 정책 5,414건으로 프로필 3종을 판정했고, 결과별 개수와 정책별 결과 해시가 변경 전후 같았다. 전체 테스트 157건도 통과했다.

## 측정에서 배운 것
- 처음 측정은 시스템 부하(load average 50 이상)가 높을 때여서 JDBC 기준값까지 5배로 튀었다. 그래서 같은 조건에서 변경 후 → 변경 전을 두 번 번갈아 재는 방식으로 바꿨다. 기준값이 함께 흔들리면 그 측정은 버린다.
- DB 시간만 보면 원인을 놓친다. **DB 실행 시간 · JDBC 기준값 · 매퍼 시간**을 나란히 재야 어느 층이 느린지 가를 수 있다(1단계 지역 대상 로딩에서도 같은 패턴).

## 파일
- `chart.png` — 변경 전후 비교 차트(두 회차 평균). 원본 `source/chart.html`
- `measurements.txt` — 측정 출력 원문(측정값, EXPLAIN ANALYZE, 결과 동일성 확인)
- `measurements.png` — `measurements.txt`를 터미널 모양으로 렌더링한 이미지. 실제 화면을 캡처한 것이 아니라 원문 로그를 그대로 옮겨 그린 것이다. 원본 `source/log.html`
- 다시 그리기: `"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --force-device-scale-factor=2 --window-size=880,476 --screenshot=chart.png file://<경로>/source/chart.html`

환경: MacBook Air M2 8GB · PostgreSQL 17 + pgvector(Colima) · Java 21 · Spring Boot 4.1.2 · MyBatis 스타터 4.0.0
