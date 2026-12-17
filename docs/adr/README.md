# 설계 결정 기록 (ADR)

되돌리기 어렵거나 이유를 잊기 쉬운 결정을 기록한다. 각 문서는 맥락, 결정, 검토한 대안, 결과(감수한 것)로 구성한다.

| 번호 | 결정 | 상태 |
|---|---|---|
| [0001](0001-modular-monolith.md) | 모듈러 모놀리스로 시작한다 | 채택 |
| [0002](0002-rule-based-eligibility.md) | 자격 판정은 규칙으로 하고 AI는 관여하지 않는다 | 채택 |
| [0003](0003-versioned-policy-snapshots.md) | 정책은 불변 버전으로 저장하고, 시간에 따라 변하는 값은 저장하지 않는다 | 채택 |
| [0004](0004-jpa-writes-mybatis-reads-flyway.md) | 쓰기는 JPA, 조회는 MyBatis, 스키마는 Flyway SQL이 기준이다 | 채택 |
| [0005](0005-source-merging-and-conflicts.md) | 여러 출처의 같은 정책은 보수적으로 연결하고, 달라지면 표시한다 | 채택 |
| [0006](0006-ai-usage-principles.md) | AI는 보조에만 쓰고, 동의·한도·최소 정보 원칙을 지킨다 | 채택 |
| [0007](0007-token-authentication.md) | 짧은 액세스 JWT와 Redis에서 회전하는 리프레시 토큰을 쓴다 | 채택 |
| [0008](0008-semantic-search-pgvector.md) | 의미 검색은 pgvector로 하고 벡터 인덱스는 만들지 않는다 | 채택 |
| [0009](0009-user-submits-and-data-minimization.md) | 신청은 사용자가 직접 하고, 개인정보는 필요한 만큼만 받는다 | 채택 |

아직 정하지 않은 것: 검색 엔진(Elasticsearch/OpenSearch) 도입, 메시지 브로커(RabbitMQ) 도입, 다중 AZ·태스크 2대 이상 구성. 현재 AWS 구성(서버 1대, 단일 AZ DB)은 [배포 가이드](../deployment.md)에 있다. 결정하면 이 목록에 추가한다.
