# ADR-0004 쓰기는 JPA, 조회는 MyBatis, 스키마는 Flyway SQL이 기준이다

- 상태: 채택 (2026-11)

## 맥락
엔티티 관계가 많은 쓰기와, 정책 수천 건을 조인·집계하는 목록 조회는 성격이 다르다. 스키마는 환경마다 같아야 하고 변경 이력이 남아야 한다.

## 결정
- **쓰기(생성·수정·삭제)는 JPA**로 모은다. 같은 테이블을 JPA와 MyBatis가 무분별하게 수정하지 않는다.
- **목록 조회·복잡한 JOIN·집계는 MyBatis**(`mapper/*/…QueryMapper.xml`)로 SQL을 직접 쓴다.
- **스키마 변경의 기준은 Flyway SQL**이고, Hibernate는 `ddl-auto=validate`로 검증만 한다.
- 상태 값은 `VARCHAR`에 영문 코드를 저장하고 `CHECK` 제약으로 허용 값을 제한한다(JPA는 `EnumType.STRING`). DB 네이티브 ENUM·참조 테이블·숫자 코드는 쓰지 않는다. 값이 늘면 자바 enum과 CHECK 변경 migration을 함께 고친다.
- 신청 상태 전이 같은 규칙은 서비스 코드의 허용 전이 표와 단위 테스트로 지키고, DB 트리거는 쓰지 않는다.

## 이 결정에서 겪은 문제와 대응
- MyBatis의 세션 캐시가 같은 트랜잭션에서 JPA가 바꾼 값을 가려서, `local-cache-scope=statement`로 문장 단위로 제한했다.
- 정책 수만큼 행이 나오는 조회는 MyBatis의 인자 이름 기반 자동 매핑 비용이 컸다. `<constructor>` resultMap으로 순서·타입을 명시해 판정 목록 조회 시간을 크게 줄였다(대상 지역 선필터까지 합친 3단계 최적화로 정책 약 4,000건일 때 0.55초 → 5,600여 건일 때 약 0.18초, `docs/portfolio/performance/`). 이런 조회는 처음부터 resultMap을 쓴다.
- `CHECK` 제약은 값이 NULL이면 통과한다. 필수 값은 `IS NOT NULL`을 명시한다.

## 검토한 대안
| 대안 | 채택하지 않은 이유 |
|---|---|
| JPA만 사용 | 대량 조인·집계를 JPQL로 쓰면 실행 계획 제어가 어렵고 PostgreSQL 기능을 쓰기 불편하다 |
| MyBatis만 사용 | 엔티티 관계·변경 감지가 필요한 쓰기 코드가 길어진다 |
| Hibernate가 스키마 생성 | 변경 이력이 남지 않고 환경 간 차이가 생긴다 |

## 결과
- 두 기술의 책임이 갈려 코드 위치로 성격을 알 수 있다.
- 엔티티만 고쳐서는 스키마가 바뀌지 않는다. 변경은 항상 migration이 먼저다.
