# 청년핏

**흩어진 청년 정책을 모아, 내가 받을 수 있는지 규칙으로 판정하고, 신청 준비까지 돕는 서비스**

청년핏(청년 + fit)은 온통청년·정부24·복지로의 청년 정책 약 5,700건을 수집해 한곳에서 검색하게 하고, 사용자의 프로필과 정책 조건을 비교해 **충족 / 미충족 / 확인 필요**로 알려 줍니다. 대상이 되는 정책은 서류 체크리스트와 진행 상태를 관리하며 신청을 준비할 수 있습니다. 실제 제출은 기관마다 인증과 시스템이 달라 자동화하지 않고, 공식 신청 페이지로 연결합니다.

## 이 프로젝트의 핵심

| 질문 | 답 |
|---|---|
| 자격은 누가 판단하나? | **AI가 아니라 규칙**입니다. 정책 조건을 구조화해 판정 엔진이 비교하고, 조건별 결과와 이유를 보여 줍니다. |
| 정보가 부족하면? | 미충족으로 단정하지 않고 **확인 필요**로 둡니다. 원문 조건에 사용자가 직접 답하면 '본인 확인'으로 표시하되 결과는 확인 필요로 유지하고, 민감한 답은 저장하지 않습니다. |
| AI는 어디에 쓰나? | 네 곳입니다. 의미 검색(자연어로 정책 찾기), 신청서 문항 초안, 제출 서류 문장 분리, 긴 원문 조건 질문 다듬기. 사용자가 쓰는 검색·초안은 동의와 일일 한도가 있고, 수집 때의 가공(서류 분리·질문 다듬기·임베딩)은 공개 원문만 보내며 실행당 상한이 있습니다. |
| 정책이 바뀌면? | 출처 원문이 바뀔 때만 새 **버전**으로 저장해 이력을 보존합니다. |

## 주요 기능

- **정책 탐색**: 키워드·지역·모집 상태·분야 검색(띄어 쓴 단어를 모두 포함한 정책을 제목·소개·기관·대상 지역에서 찾고, 로그인하면 내 거주 지역이 기본값, 마감 정책 기본 숨김), 번호 페이지, 정책 목록 카드의 내 판정 배지, 정책 상세와 출처·최신성 표시, 신청 화면과 기관 홈·안내 화면을 구분한 공식 링크, 자연어 의미 검색(이름 일치 정책 함께 표시, 검색어의 지역명 반영, 내 판정 배지, 마감 정책 기본 숨김)
- **자격 판정**: 내 프로필 기준 정책별 조건 판정과 근거, 비교할 조건이 없는 정책은 '등록된 조건이 없어요'로 구분해 원문 확인을 안내, 판정 결과 목록(같은 모집 상태 안에서 내 조건에 맞는 정책 우선·마감일 순, 마감 정책 기본 숨김)
- **확인 필요 조건 답변**: 구조화하지 못한 원문 조건에 직접 답하면 '본인 확인'으로 표시(결과는 확인 필요로 유지, 긴 원문은 쉬운 말 질문으로 표시)
- **신청 준비**: 관심 정책 저장, 신청 진행 상태 관리(허용된 전이만), 서류 체크리스트, AI 신청서 초안
- **계정**: 가입·메일 인증·로그인·비밀번호 재설정·탈퇴, AI 전송 동의와 철회

## 화면

| 메인 | 내 판정 결과 |
|---|---|
| ![메인 화면: 3D 스크롤 소개와 조합 검색](docs/images/home.png) | ![내 판정 결과: 받을 수 있어요·확인이 필요해요·조건이 안 맞아요 개수와 목록](docs/images/eligibility.png) |
| 스크롤하면 분야별로 정책을 둘러보는 3D 소개와 지역·모집 상태 검색 | 내 프로필을 기준으로 규칙 판정한 결과와 개수(마감 정책은 기본으로 숨김) |

| 정책 상세와 조건별 판정 | 신청 준비 |
|---|---|
| ![정책 상세: 조건별 충족 표시와 원문 조건에 직접 답하는 버튼](docs/images/policy-detail.png) | ![신청 상세: 진행 단계, 서류 체크리스트, AI 신청서 초안](docs/images/application-detail.png) |
| 조건마다 충족·확인 필요를 표시하고, 원문 조건은 직접 답해 본인 확인으로 표시 | 진행 상태 관리, 서류 체크리스트, 동의한 사용자의 AI 초안 |

## 숫자로 보기

| 항목 | 결과 |
|---|---|
| 수집 정책 | 약 5,700건 (온통청년 · 정부24 · 복지로, 중복은 연결) |
| 판정 목록 응답 | 전체 정책 판정(마감 포함) **0.55초(약 4,000건) → 약 0.18초(5,600여 건)** (3단계 최적화, 단계별 효과는 같은 조건 A/B 측정) |
| 의미 검색 정확도 | 상위 5개 정답률 **0.92 대 0.28** (키워드 검색 대비, 질의 12개, 마감 필터 없음). 문장형 질의 8개는 키워드 검색 결과가 0건. 질의 40개 평가(마감 제외)에서는 P@5 **0.66 대 0.21** |
| 키워드 검색 | 두 단어 검색 "서울 월세" **0건 → 8건**. 단어별 비교로 바꾼 뒤 응답 125~175ms(이전 한 덩어리 비교는 약 110~125ms) |
| 의미 검색 DB 시간 | 거리 계산 중앙값 62ms (벡터 인덱스 없이) |
| 테스트 | 359건(유료 AI 호출 시범 2건은 건너뜀), 실제 PostgreSQL 사용. 매 push마다 GitHub Actions에서 실행 |

측정 과정과 원문 데이터는 [`docs/portfolio/performance/`](docs/portfolio/performance/README.md)에 있습니다.

## 기술 스택

| 영역 | 기술 |
|---|---|
| Backend | Java 21, Spring Boot 4.1.2, Spring Security(JWT), Spring Data JPA, MyBatis, Flyway |
| Frontend | React, TypeScript, Vite, Tailwind CSS, shadcn/ui, TanStack Query, three.js |
| Database | PostgreSQL 17, pgvector |
| Cache | Redis (리프레시 토큰, 요청 제한, 동기화 잠금) |
| AI | Spring AI 2.0, OpenAI (채팅·임베딩) |
| Infra | Docker, Docker Compose(로컬), GitHub Actions(CI), AWS(ECS on EC2, ALB·HTTPS, RDS PostgreSQL, ECR, CloudWatch Logs) |

## 아키텍처

하나의 Spring Boot 애플리케이션을 도메인별 모듈로 나눈 **모듈러 모놀리스**입니다. 서버는 세션을 두지 않아 여러 대로 늘릴 수 있게 설계했습니다.

```mermaid
flowchart LR
  user["사용자"] --> web["React 프런트엔드"] --> api["Spring Boot API<br/>user · policy · eligibility<br/>application · region"]
  api --> pg[("PostgreSQL + pgvector")]
  api --> redis[("Redis")]
  api --> oai["OpenAI"]
  job["정책 동기화 작업"] --> pub["온통청년 · 정부24 · 복지로"]
  job --> pg
```

| 설계 포인트 | 내용 |
|---|---|
| 판정 엔진 | DB·프레임워크에 의존하지 않는 순수 Java. 조건은 AND/OR 그룹 트리 |
| 정책 버전 | 원문 해시가 바뀔 때만 새 버전. AI 결과는 원문 해시를 키로 캐시해 같은 글로 버전이 쌓이지 않게 함 |
| 수집 | 세 출처를 순서대로 수집하고 같은 정책은 연결. Redis 잠금으로 여러 인스턴스에서도 한 곳만 실행 |
| 데이터 접근 | 쓰기는 JPA, 목록 조회·집계는 MyBatis. 스키마는 Flyway SQL이 기준이고 Hibernate는 검증만 |
| 인증 | 액세스 토큰(JWT) + 회전하는 리프레시 토큰(HttpOnly 쿠키). 재사용 감지 시 해당 계정 토큰 전체 폐기 |

자세한 구조와 흐름도는 [아키텍처 문서](docs/architecture.md)에 있습니다.

## 문서

| 문서 | 내용 |
|---|---|
| [요구사항 정의서](docs/requirements.md) | 기능·비기능 요구사항과 구현 상태 |
| [아키텍처](docs/architecture.md) | 구성, 모듈 의존, 핵심 흐름, 설계 결정, AWS 배포 구성 |
| [설계 결정 기록(ADR)](docs/adr/README.md) | 모듈러 모놀리스, 규칙 기반 판정, 정책 버전, AI 사용 원칙 등 9개 결정과 대안 |
| [ERD](docs/ERD.md) | 테이블 설계 |
| [AWS 배포 가이드](docs/deployment.md) | 구성, 만드는 순서, 이미지 배포, 정리 순서, 비용 추정 |
| [API 명세](docs/api/openapi.json) | OpenAPI 3.1. 실행 중에는 `/swagger-ui/index.html` |
| [성능·검색 평가 기록](docs/portfolio/performance/README.md) | 문제 → 원인 → 해결 → 결과 |

## 실행 방법

필요한 것: JDK 21, Node.js 24, Docker 런타임(macOS는 Colima 기준)

**1. 인프라 실행** (PostgreSQL+pgvector, Redis, Mailpit)

```bash
colima start --profile youthmate
```

프로젝트 루트에 `.env`를 만들어 `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`를 정한 뒤 실행합니다.

```bash
docker compose up -d
```

**2. 시크릿 설정**: 프로젝트 루트에 `application.secret.properties`를 만듭니다(저장소에 올리지 않는 파일). 필요한 키는 다음과 같습니다.

| 키 | 용도 |
|---|---|
| `spring.datasource.url` · `.username` · `.password` | 위 PostgreSQL 접속 정보 |
| `youthmate.jwt.secret` | 토큰 서명 키 (Base64, 256비트 이상) |
| `spring.mail.username` · `.password` | 인증 메일 발송 계정 |
| `spring.ai.openai.api-key` | AI 기능. 기동에는 값만 있으면 되고, AI 기능을 쓸 때만 실제 키가 필요 |
| `youthmate.youth-center.api-key` · `youthmate.gov24.service-key` | 정책 수집(공공데이터 인증키). 수집을 실행할 때만 필요 |

**3. 백엔드 실행**

```bash
./gradlew bootRun
```

시작하면 Flyway가 스키마를 만듭니다. 정책 수집은 기본으로 꺼져 있어, 인증키 없이 화면을 보려면 개발용 정책 시드를 넣을 수 있습니다.

```bash
docker exec -i youthmate-postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d youthmate' < scripts/dev-seed/policies.sql
```

**4. 프런트엔드 실행**

```bash
cd frontend && npm install && npm run dev
```

**테스트**: 인프라를 켠 상태에서 실행합니다. 테스트는 OpenAI를 호출하지 않습니다.

```bash
./gradlew test
```

## 디렉터리

```
src/main/java/com/youthmate/
  domain/{user, policy, eligibility, application, region}   도메인 모듈
  global/                                                    보안·예외·요청 제한·설정
src/main/resources/{db/migration, mapper}                    Flyway SQL, MyBatis 매퍼
frontend/                                                    React 앱
docs/                                                        요구사항·아키텍처·ERD·API·성능 기록
scripts/dev-seed/                                            개발용 시드
```

## 현재 상태

- **완료**: 인증, 프로필, 정책 수집(3개 출처), 규칙 기반 자격 판정, 의미 검색, 관심 정책, 신청 관리, 체크리스트, AI 신청서 초안, 프런트엔드 전체 화면, AWS 배포(HTTPS, 무중단 롤링 배포)
- **예정**: 소셜 로그인, 알림, 정책 질의응답(챗봇), 다중 AZ·지표 알람
- **알려진 한계**: 문장으로 된 조건 중 규칙으로 바꾸지 못한 것은 "확인 필요"로 남습니다. 최종 자격 판단과 신청은 각 공식 기관을 통해 진행해야 합니다.
