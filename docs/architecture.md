# 시스템 아키텍처

청년핏(YouthMate)의 구조를 현재 구현 기준으로 정리한다. 운영 구성은 6장에 따로 적고, 아직 만들지 않은 구성(다중 AZ, 메시지 브로커, 검색 엔진)은 미구현으로 표시한다.

기준일 2026-12-23 · 관련 문서: [요구사항 정의서](requirements.md) · [설계 결정 기록](adr/README.md) · [ERD](ERD.md) · [API 명세](api/openapi.json)

## 1. 구조 한눈에 보기

하나의 Spring Boot 애플리케이션을 도메인별 모듈로 나눈 **모듈러 모놀리스**다. 데이터는 PostgreSQL이 기준이고, Redis는 토큰·요청 제한·동기화 잠금에만 쓴다.

```mermaid
flowchart LR
  user["사용자 브라우저"]
  subgraph fe["Frontend"]
    web["React · TypeScript · Vite<br/>TanStack Query"]
  end
  subgraph be["Backend · Spring Boot 4.1.2 · Java 21"]
    api["REST API<br/>Spring Security JWT"]
    mods["도메인 모듈<br/>user · policy · eligibility<br/>application · region"]
    job["정책 동기화 작업<br/>@Scheduled"]
  end
  subgraph data["데이터"]
    pg[("PostgreSQL 17<br/>+ pgvector")]
    redis[("Redis")]
  end
  subgraph ext["외부 서비스"]
    pub["공공 API<br/>온통청년 · 정부24 · 복지로"]
    oai["OpenAI<br/>채팅 · 임베딩"]
    smtp["SMTP<br/>인증·재설정 메일"]
  end
  user --> web --> api --> mods
  mods --> pg
  mods --> redis
  mods --> oai
  mods --> smtp
  job --> pub
  job --> pg
  job --> oai
  job --> redis
```

| 구성 | 기술 | 역할 |
|---|---|---|
| 프런트엔드 | React, TypeScript, Vite, Tailwind CSS·shadcn/ui, TanStack Query, three.js(메인 화면) | 화면과 서버 상태 캐시 |
| 백엔드 | Java 21, Spring Boot 4.1.2, Spring Security(OAuth2 Resource Server) | API, 판정, 수집, AI 호출 |
| 데이터 저장 | PostgreSQL 17 + pgvector | 모든 영속 데이터와 정책 임베딩. 스키마는 Flyway SQL이 기준이고 Hibernate는 검증만 한다 |
| 캐시·잠금 | Redis | 리프레시 토큰 저장, 요청 제한 카운터, 동기화 분산 잠금 |
| AI | Spring AI 2.0 + OpenAI | 서류 분리·질문 다듬기·신청서 초안(채팅 모델), 의미 검색(임베딩 모델) |
| 메일 | Spring Mail, Gmail SMTP(로컬 테스트는 Mailpit) | 가입 인증, 비밀번호 재설정 |

## 2. 도메인 모듈과 의존 방향

패키지는 `domain/<모듈>/{controller, service, repository, entity, dto, ...}` 구조다. 모듈 사이 의존은 한 방향이고 순환이 없다.

```mermaid
flowchart TD
  application["application<br/>신청·체크리스트·AI 초안"]
  eligibility["eligibility<br/>규칙 기반 자격 판정"]
  policy["policy<br/>정책 조회·수집·구조화·AI 검색"]
  user["user<br/>인증·프로필·동의"]
  region["region<br/>시도·시군구"]
  application --> policy
  application --> user
  eligibility --> policy
  eligibility --> user
  policy --> region
  policy --> user
  user --> region
```

| 모듈 | 책임 |
|---|---|
| `user` | 가입·메일 인증·로그인·토큰 회전·비밀번호 재설정·탈퇴, 프로필, AI 전송 동의 |
| `policy` | 정책 검색·상세, 수집(`collect`), 서류 AI 분리(`structuring`), 임베딩·의미 검색(`search`), 관심 정책 |
| `eligibility` | 판정 엔진(`engine`)과 판정 목록·본인 답변 API, 원문 조건 질문 다듬기, AI 검색 API(`policy`의 검색 결과에 내 판정 결합) |
| `application` | 신청 진행 상태, 서류 체크리스트, AI 신청서 초안(`draft`) |
| `region` | 지역 코드 조회 |
| `global` | 보안 설정, 예외 응답, 요청 제한, OpenAPI 설정 |

**데이터 접근 분담**: 쓰기와 엔티티 관계는 JPA, 목록 조회·JOIN·집계는 MyBatis(`mapper/*/…QueryMapper.xml` 5개)가 맡는다. 같은 테이블을 두 쪽이 무분별하게 수정하지 않도록 쓰기는 JPA로 모았다.

## 3. 핵심 흐름

### 3.1 정책 수집·동기화

세 출처를 순서대로 수집한다(온통청년 → 정부24 → 복지로). 정부24는 온통청년과, 복지로는 둘 다와 중복을 확인하므로 이 순서가 필요하다.

```mermaid
flowchart TD
  trig["스케줄 또는 기동 시 실행"] --> lock{"Redis 잠금<br/>lock:policy-sync"}
  lock -- "이미 실행 중" --> skip["건너뜀"]
  lock -- "획득" --> yc["온통청년 수집"]
  yc --> g24["정부24 수집"]
  g24 --> bk["복지로 수집"]
  bk --> qt["원문 조건 질문 다듬기<br/>(켜져 있을 때)"]
  qt --> emb["정책 임베딩 갱신<br/>(켜져 있을 때)"]
  emb --> unlock["내 잠금만 해제"]
  yc -. "한 출처가 실패해도<br/>다음 출처는 계속" .-> g24
  subgraph one["출처 하나의 처리"]
    fetch["API 호출 · 재시도 · 제한 시간"] --> map["정책 스냅샷으로 변환<br/>조건·지역·기간·서류 정규화"]
    map --> hash{"원문 해시가 같은가"}
    hash -- "같음" --> same["변경 없음"]
    hash -- "다름" --> ver["새 정책 버전 저장<br/>조건·지역·체크리스트 포함"]
  end
```

- **버전 기록**: 출처 원문의 해시가 바뀔 때만 새 `policy_versions`를 만든다. 이력이 남고, 같은 내용으로는 버전이 쌓이지 않는다.
- **정책 연결**: 같은 정책이 여러 출처에 있으면(제목·기관 일치) 하나의 정책에 출처를 연결하고, 값이 다르면 충돌 플래그를 남긴다.
- **원본 값 보정**: 원문과 다른 지역 코드는 바로잡고, 신청자 나이가 아닌 값이나 목록에 '기타'가 섞인 조건은 미충족으로 확정하지 않고 확인 필요로 남긴다(규칙은 [ERD](ERD.md)).
- **보관**: 출처 응답에서 일정 기간 사라진 정책은 보관 처리한다.
- **분산 안전**: 여러 인스턴스가 같은 시각에 깨어나도 Redis 잠금(TTL 60분, 내가 건 잠금만 해제)으로 한 곳에서만 돈다.
- **AI 사용**: 제출 서류 문장 분리, 긴 원문 조건 질문 다듬기, 정책 임베딩에 쓰고 판정에는 쓰지 않는다. 서류 분리와 질문 다듬기는 원문 SHA-256, 임베딩은 글 해시로 결과를 남겨 같은 글을 다시 호출하지 않는다. 서류·질문 캐시는 AI가 꺼져도 읽고, 결과가 없으면 규칙 기반으로 대체한다.

### 3.2 정책 조회

- **키워드 검색**: 공백으로 나눈 단어를 모두 포함한 정책을 찾는다. 단어마다 제목·소개·기관 이름과 대상 지역 이름을 본다. 대상 지역이 맞는 정책은 먼저 모아 `IN`으로 비교한다([측정 기록](portfolio/performance/2026-12-20-keyword-search-words/README.md)).
- **재등록 정책**: 같은 출처에서 제목·기관·지원 내용이 같으면 가장 나중에 등록된 것만 목록에 보여 준다([ADR-0005](adr/0005-source-merging-and-conflicts.md)).
- **공식 링크**: 원본 신청 주소의 절반 이상이 기관 홈이라, 조회할 때 신청 화면(`applicationUrl`)·기관 홈(`siteUrl`)·관련 안내 화면(`noticeUrl`)으로 나눈다. 원본 값은 바꾸지 않는다.
- **모집 상태**: 저장하지 않고 신청 기간과 오늘 날짜로 계산한다. 모집 예정은 시작일 순으로 보여 준다.

### 3.3 규칙 기반 자격 판정

AI는 판정에 관여하지 않는다. 판정 엔진(`eligibility/engine`)은 DB·프레임워크에 의존하지 않는 순수 Java이고, 입력은 신청자 정보(`Applicant`)와 정책 규칙(`PolicyRules`), 출력은 조건별 결과(`EligibilityResult`)다.

```mermaid
sequenceDiagram
  participant C as 클라이언트
  participant S as EligibilityService
  participant M as MyBatis 조회
  participant E as EligibilityEngine
  C->>S: 판정 요청(JWT)
  S->>M: 프로필, 정책 현재 버전의 규칙 그룹·조건·값
  M-->>S: 한 번에 묶어서 조회
  S->>E: Applicant, PolicyRules
  E-->>S: 조건별 충족 · 미충족 · 확인 필요 + 근거
  S->>S: 원문 조건의 본인 답변을 본인 확인으로 표시(결과는 그대로)
  S-->>C: 판정 결과와 이유
```

- 조건은 AND/OR 그룹 트리다. 답하지 않은 항목이나 구조화하지 못한 원문 조건은 미충족이 아니라 **확인 필요**로 둔다.
- 민감한 원문 조건의 답은 저장하지 않고 요청 본문으로만 받아 이번 응답의 본인 확인 표시에만 쓴다.
- 판정 목록은 정책을 한 번에 판정한다. 마감 정책은 기본으로 빼고(`includeClosed=true`면 포함) 판정한다.
- 원문 조건 질문은 다듬은 문장 캐시가 있으면 그 문장을, 없으면 규칙으로 정리한 원문을 보여 준다(표시 전용).
- 전체 정책(마감 포함) 판정은 MyBatis 결과 매핑을 `constructor` resultMap으로 명시하는 등 3단계 최적화로 약 0.55초(정책 약 4,000건)에서 약 0.18초(5,600여 건)로 줄었다(측정 기록은 [`portfolio/performance/`](portfolio/performance/)).

### 3.4 AI 기능과 동의·한도

AI를 쓰는 곳은 네 곳이다. 사용자 정보를 보내는 검색·초안은 AI 전송 동의가 있어야 하고 사용자별·서비스별 일일 한도가 있다. 수집 때의 가공은 공개 원문만 보내고 실행당 상한을 둔다. 모두 응답이 없으면 제한 시간 뒤 끊는다.

| 기능 | 모델 | 입력 | 한도 |
|---|---|---|---|
| 의미 검색 | 임베딩(`text-embedding-3-small`) | 검색어 한 줄 | 사용자 30회·전체 3,000회/일 |
| 신청서 초안 | 채팅 모델 | 정책 내용과 최소한의 신청자 정보 | 사용자 10회·전체 300회/일 |
| 서류 분리(수집 시) | 채팅 모델 | 정책의 제출 서류 문장 | 출처별 실행당 100회(합계 최대 200회) |
| 질문 다듬기(수집 시) | 채팅 모델 | 100자 이상인 원문 조건 | 실행당 300회 |

```mermaid
sequenceDiagram
  participant C as 클라이언트
  participant W as AiSearchController<br/>(eligibility)
  participant A as AiSearchService<br/>(policy)
  participant O as OpenAI 임베딩
  participant D as PostgreSQL pgvector
  participant E as EligibilityService
  C->>W: GET /api/policies/ai-search?q=...
  W->>A: 검색
  A->>A: AI 동의 확인 · 검색어의 지역 해석 · 일일 한도 확인
  A->>O: 검색어 임베딩(제한 시간 5초)
  A->>D: 제목 검색(이름 일치)
  O-->>A: 벡터
  A->>D: 지역·모집 상태 필터 + 코사인 거리순 조회
  D-->>A: 가까운 정책
  A->>A: 1위 거리로 유사도 하한 확인
  A-->>W: AI 결과 · 이름 일치 정책
  W->>E: 내 판정 조회
  E-->>W: 정책별 판정
  W-->>C: 정책 목록 + 판정 배지
```

- 모집 상태를 고르지 않으면 마감 정책은 뺀다(`includeClosed=true`면 포함).
- 1위 코사인 거리가 0.65를 넘으면 관련도 낮음을 안내하고, 0.75를 넘으면 AI 결과를 비운다(이름 일치 정책은 남긴다).
- 지역을 고르지 않았고 검색어의 지역이 하나로 정해지면 그 지역으로 좁힌다. 줄임말(국취제, 알바)은 제목 검색에서 정식 이름으로도 찾는다.

정책 임베딩은 수집 뒤 글이 바뀐 정책만 다시 만든다. 지금은 벡터 인덱스 없이 전체를 거리순으로 정렬해도 DB 시간이 중앙값 62ms라 인덱스를 만들지 않았다.

### 3.5 인증과 토큰

```mermaid
sequenceDiagram
  participant C as 브라우저
  participant A as AuthController
  participant R as Redis
  C->>A: POST /api/auth/login
  A-->>C: 액세스 토큰(JWT, 본문)<br/>리프레시 토큰(HttpOnly·Secure·SameSite=Strict 쿠키, 경로 /api/auth)
  Note over C,A: 액세스 토큰 만료 시
  C->>A: POST /api/auth/token/refresh (쿠키)
  A->>R: 리프레시 토큰 회전(원자적 Lua)
  alt 이미 쓴 토큰의 재사용
    R-->>A: 재사용 감지
    A-->>C: 401, 해당 계정의 토큰 폐기
  else 정상
    A-->>C: 새 액세스·리프레시 토큰
  end
```

- 서버는 세션을 두지 않는다(Stateless). 액세스 토큰은 Spring Security Resource Server가 검증하므로 서버를 여러 대로 늘려도 같은 방식으로 동작한다.
- 응답이 중간에 끊겨 옛 쿠키가 다시 오는 경우를 탈취로 오판하지 않도록, 재사용 판정에 30초 유예를 둔다.
- 로그인·메일 발송·링크 확인은 Redis 카운터로 IP·계정별 횟수를 제한한다.

## 4. 개발·품질 파이프라인 (현재)

```mermaid
flowchart LR
  push["git push / PR"] --> ci["GitHub Actions"]
  ci --> be["백엔드<br/>./gradlew test<br/>PostgreSQL+pgvector · Redis · Mailpit 컨테이너"]
  ci --> fe["프런트엔드<br/>npm ci · lint · build"]
  ci --> img["Docker<br/>이미지 빌드"]
```

- 테스트는 실제 PostgreSQL을 쓴다(CI는 서비스 컨테이너, 로컬은 Docker Compose). OpenAI는 호출하지 않는다.
- 루트 `Dockerfile`은 멀티 스테이지 빌드로 JRE 이미지를 만든다. 시크릿 파일 없이도 기동·테스트가 된다.
- 로컬 환경: Colima + Docker Compose(PostgreSQL+pgvector, Redis, Mailpit).

## 5. 주요 설계 결정

각 결정의 맥락과 검토한 대안은 [설계 결정 기록](adr/README.md)에 있다.

| 결정 | 이유 | 감수한 것 |
|---|---|---|
| 모듈러 모놀리스 | 1인 개발에서 복잡도를 낮추고, 다중 서버 운영·배포는 그대로 익힐 수 있다 | 모듈 독립 배포·확장은 불가(필요해지면 분리 검토) |
| 자격은 규칙으로 판정, AI는 보조 | 판정 근거를 설명할 수 있어야 하고 AI 오류로 틀린 안내를 하면 안 된다 | 구조화하지 못한 원문 조건은 "확인 필요"로 남는다 |
| 정책을 버전으로 저장 | 조건이 바뀌어도 과거 판정·신청 맥락이 보존된다 | 원문 변동이 버전 폭증으로 이어지지 않게 해시·AI 결과 캐시가 필요했다 |
| JPA(쓰기) + MyBatis(조회) | 엔티티 관계는 JPA가 편하고, 대량 조인·집계는 SQL을 직접 쓰는 편이 빠르고 투명하다 | 두 계층의 캐시·트랜잭션 경계를 맞춰야 한다(MyBatis 1차 캐시를 문장 단위로 제한) |
| Flyway가 스키마 기준, Hibernate는 validate | 스키마 변경이 SQL로 남고 환경 간 차이가 없다 | 엔티티만 고쳐서는 스키마가 바뀌지 않는다 |
| pgvector를 PostgreSQL 안에 둠 | 별도 벡터 DB 없이 같은 트랜잭션·백업 대상에 둘 수 있다 | 데이터가 훨씬 커지면 인덱스 도입이나 분리가 필요하다 |
| 수집 작업을 Redis 잠금으로 단일 실행 | 여러 인스턴스에서도 중복 수집 없이 동작한다 | 작업이 길어지면 TTL(60분)을 넘기지 않게 관리해야 한다 |
| 신청서 자동 제출 제외 | 기관별 인증·시스템이 달라 안전하게 자동화할 수 없다 | 사용자가 공식 사이트에서 직접 제출한다 |

## 6. 배포 구성 (AWS)

서울 리전에 올려 HTTPS 주소로 공개했다. 만드는 순서와 정리 순서, 비용은 [AWS 배포 가이드](deployment.md)에 있다. 지원·면접 기간에만 공개하는 운영이라 쓰지 않을 때는 지운다.

```mermaid
flowchart LR
  user["사용자"] --> alb["로드밸런서 (ALB)<br/>HTTPS · 상태 확인"]
  subgraph vpc["기본 VPC (서울)"]
    alb --> app["앱 컨테이너 (ECS on EC2, 태스크 1)<br/>화면 + API"]
    app --> redis["Redis (같은 EC2 컨테이너)"]
    app --> rds[("RDS PostgreSQL 17<br/>단일 AZ")]
  end
  ecr["ECR 이미지"] -.-> app
  ssm["SSM 파라미터 (비밀 값)"] -.-> app
  app --> cw["CloudWatch Logs (30일)"]
```

| 항목 | 상태 |
|---|---|
| ECS on EC2, ALB(HTTPS), RDS, ECR, CloudWatch Logs, SSM 파라미터 | 구성·배포 완료. 2026-12-20부터 일시 중지. 화면은 앱 jar에 포함해 화면과 API가 같은 주소다 |
| 롤링 배포 | 새 태스크가 정상이 된 뒤 이전 태스크를 내리고, 실패하면 배포 회로 차단기로 되돌린다. 이전 작업 정의 리비전으로도 되돌릴 수 있다 |
| 운영 설정 | `prod` 프로필: 프록시 뒤 클라이언트 IP 사용, 운영 도메인 메일 링크, API 문서(Swagger) 비공개. 수집·AI 기능은 환경 변수로 켠다 |
| 다중 AZ·태스크 2대 이상, Blue-Green 배포, 지표 알람 | 미구현. 비용 때문에 단일 구성으로 두었다 |
| RabbitMQ(비동기 작업) | 검토만 했다. 지금은 `@Async`·`@Scheduled`로 충분해 도입하지 않았다 |
| Elasticsearch/OpenSearch(전문 검색) | 미결정. 지금은 PostgreSQL 검색과 pgvector 의미 검색으로 충분했다 |
| S3(파일 저장) | 파일 업로드 기능이 없어 사용하지 않는다 |

## 7. 알려진 한계와 위험
- 정책 조건은 문장을 규칙으로 바꾸는 변환에 의존해, 변환하지 못한 문장은 "확인 필요"로 남는다. 확인 필요 비율이 큰 것이 현재 판정의 가장 큰 한계다.
- 외부 공공 API는 응답이 느리거나 끊기는 일이 있다(복지로 지자체 목록은 약 절반이 시간 초과). 제한 시간과 재시도로 버티지만 그날 일부 출처가 비는 경우를 허용한다.
- 의미 검색 평가는 질의 40개·판정자 1명이라 표본이 작다. 오타·동의어·줄임말(P@5 0.33)과 부정·영어·혼용(0.47) 질의가 약하다. 줄임말은 이름 일치 검색으로 일부만 보완했다. 단어형 질의는 마감을 빼고 비교하면 P@5가 키워드 검색과 같지만, 지금 신청 가능한 정답률은 키워드(0.74)보다 낮다(0.54).
- 운영은 서버 1대·단일 AZ DB·같은 서버의 Redis 한 곳이라 서버나 AZ 장애에는 서비스가 멈춘다. Redis에는 영속 설정이 없어 서버가 교체되면 로그인 토큰이 사라지고 사용자는 다시 로그인한다.
