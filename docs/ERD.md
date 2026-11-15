# YouthMate ERD 초안

> 상태: 설계 초안 — SQL 테이블 및 JPA 엔티티 구현 전 검토용
> 기준: HANDOVER.md의 MVP 범위와 대화에서 확정한 제품·데이터 원칙

## 1. 설계 목표와 확정 사항

- 사용자는 프로필을 한 번 작성해 알고 있는 정책뿐 아니라 모르는 정책도 탐색한다. 정보가 부족한 정책도 후보에서 숨기지 않고 `NEEDS_REVIEW`로 표시한다. 여러 정책에 공통으로 필요한 보완 정보는 프로필에서 묶어 안내한다.
- 프로필 기본 정보는 생년월일, 시·군·구 행정 코드, 현재 취업 상태다. 상세 주소는 저장하지 않는다. 개인 연소득은 선택 입력이며 세전 금액과 기준 연도를 함께 둔다. 가구 소득과 가구원 수는 정책이 요구할 때만 추가로 받는다.
- 프로필 값을 모름·미입력한 경우 자격을 단정하지 않는다. 지원 자격에 필요한 기준일, 소득 기준 등 원문이 모호하면 자동 탈락시키지 않고 확인 대상으로 남긴다.
- 인증은 이메일·비밀번호, Kakao, Google을 지원한다. 로그인 수단을 사용자 계정과 별도 연결하고, 같은 이메일만으로 자동 병합하지 않는다. 기존 계정에 로그인한 사용자가 새 수단을 명시적으로 연결한다.
- 하나의 내부 정책은 여러 공식 출처와 연결될 수 있다. 정책의 자격·기간·서류·지원 내용처럼 판단에 영향을 주는 변경에만 새 버전을 만든다. 확인일만 바뀌면 버전을 새로 만들지 않는다.
- 자격 규칙은 중첩 AND/OR 그룹과 조건으로 표현한다. 평가 결과는 `ELIGIBLE`, `INELIGIBLE`, `NEEDS_REVIEW`로 구분한다.
- 신청은 시도마다 별도 기록으로 만들고, 이전 신청과 상태 변경 이력을 보존한다. 체크리스트는 해당 정책 버전의 공식 서류·절차만 포함하고, 진행 상태는 신청별로 분리한다. 실제 신청 제출은 사용자가 직접 한다.
- 계정 삭제 시 프로필, 인증 수단, 관심 정책, 자격 판정, 신청·체크리스트 이력을 함께 삭제한다. 공용 정책·출처 정보는 유지한다.
- 모든 상태·코드 컬럼은 `VARCHAR`에 영문 대문자 코드를 저장하고 `CHECK` 제약으로 허용 값을 제한한다. JPA는 `@Enumerated(EnumType.STRING)`을 쓰며, 값을 바꿀 때 자바 enum과 Flyway의 `CHECK` 변경 migration을 함께 수정한다. PG 네이티브 ENUM, 참조 테이블, 숫자 코드는 쓰지 않는다.
- 일반 데이터 쓰기는 JPA가 담당하고, MyBatis는 복잡한 조회·JOIN·집계 전용이다. Flyway SQL migration이 스키마 변경의 기준이며 Hibernate는 스키마 검증만 한다.

## 2. 관계 초안

```mermaid
erDiagram
    USERS ||--o{ USER_AUTH_IDENTITIES : authenticates_with
    USER_AUTH_IDENTITIES ||--o{ AUTH_EMAIL_TOKENS : issues
    USERS ||--|| USER_PROFILES : has
    USERS ||--o{ SAVED_POLICIES : saves
    POLICIES ||--o{ SAVED_POLICIES : saved_as
    POLICIES ||--o{ POLICY_VERSIONS : has
    POLICIES ||--o{ POLICY_SOURCES : cited_by
    POLICY_VERSIONS ||--o{ POLICY_VERSION_SOURCES : supported_by
    POLICY_SOURCES ||--o{ POLICY_VERSION_SOURCES : cited_as
    POLICY_VERSIONS ||--o{ POLICY_VERSION_REGION_TARGETS : applies_in
    POLICY_VERSIONS ||--o{ ELIGIBILITY_RULE_GROUPS : defines
    ELIGIBILITY_RULE_GROUPS ||--o{ ELIGIBILITY_RULE_GROUPS : nests
    ELIGIBILITY_RULE_GROUPS ||--o{ ELIGIBILITY_CONDITIONS : contains
    USERS ||--o{ ELIGIBILITY_ASSESSMENTS : receives
    POLICY_VERSIONS ||--o{ ELIGIBILITY_ASSESSMENTS : assessed_against
    ELIGIBILITY_ASSESSMENTS ||--o{ ASSESSMENT_CONDITION_RESULTS : explains
    ELIGIBILITY_CONDITIONS ||--o{ ASSESSMENT_CONDITION_RESULTS : evaluated_as
    USERS ||--o{ POLICY_APPLICATIONS : manages
    POLICIES ||--o{ POLICY_APPLICATIONS : applied_for
    POLICY_VERSIONS ||--o{ POLICY_APPLICATIONS : started_under
    POLICY_APPLICATIONS ||--o{ APPLICATION_STATUS_HISTORY : changes
    POLICY_VERSIONS ||--o{ POLICY_CHECKLIST_ITEMS : defines
    POLICY_APPLICATIONS ||--o{ APPLICATION_CHECKLIST_PROGRESS : tracks
    POLICY_CHECKLIST_ITEMS ||--o{ APPLICATION_CHECKLIST_PROGRESS : checked
```

## 3. 테이블 초안

### `users`

내부 사용자 계정의 기준 레코드다. 로그인 제공자별 식별값은 이 테이블에 직접 넣지 않는다.

- `id` — 내부 PK (`BIGINT` 자동 증가; 모든 테이블 공통, 2026-11-15 확정)
- 계정 상태 컬럼은 MVP에서 두지 않는다(정지·관리자 기능이 범위 밖, 이메일 인증은 `email_verified_at`으로 표현). 필요해지면 기본값 `ACTIVE`로 후속 migration에서 추가한다.
- `created_at`, `updated_at`

### `user_auth_identities`

이메일 로그인과 소셜 계정을 하나의 사용자에 명시적으로 연결한다.

- `id`, `user_id` FK
- `provider` — `LOCAL`, `KAKAO`, `GOOGLE`
- `provider_subject` — 제공자가 발급한 안정적인 사용자 식별자
- `login_email_normalized` — 로컬 이메일 로그인용 정규화 주소; 소셜 주소는 로그인 키로 간주하지 않음
- `password_hash` — `LOCAL`에서만 사용; 원문 비밀번호는 저장하지 않음
- `email_verified_at`, `created_at`
- 제약: `(provider, provider_subject)` unique; 로컬 이메일은 대소문자 정규화 후 unique
- 계정 연결은 인증된 기존 사용자 세션에서 수행한다. 이메일 일치만으로 계정을 자동 병합하지 않는다.
- 이메일+비밀번호(`LOCAL`) 가입은 이메일 인증을 완료해야 로그인할 수 있다. `email_verified_at`이 NULL이면 미인증이며 로그인 시 검사한다. 소셜 로그인은 제공자 본인 확인을 쓰므로 별도 이메일 인증을 하지 않는다.

### `auth_email_tokens`

이메일 인증과 비밀번호 재설정 링크에 쓰는 일회용 토큰이다(가칭, 2026-11-15 확정). 로그인용 JWT와는 별개다.

- `id`, `identity_id` FK(`user_auth_identities`, `LOCAL` 수단만 대상)
- `purpose` — `EMAIL_VERIFICATION`, `PASSWORD_RESET` (문자열 + `CHECK`)
- `token_hash` — 랜덤 토큰의 SHA-256 해시(unique). 토큰 원문은 메일에만 담고 DB에 저장하지 않는다.
- `expires_at`(재설정 30분, 인증 24시간), `used_at`, `created_at`
- 규칙: 한 번 쓰면 무효화하고, 같은 목적으로 새로 요청하면 이전 미사용 토큰도 무효화한다. 재설정 요청 응답은 가입 여부와 관계없이 동일하게 한다. 미인증 계정은 재설정 대신 인증 메일 재발송으로 안내한다.
- 색인 후보: `(identity_id, purpose)`. 사용자 삭제 시 함께 삭제한다.

### `user_profiles`

자격 분석에 필요한 사용자 제공 정보다. `profile_revision`은 프로필 변경 후 과거 판정이 최신 정보 기준인지 구별하는 번호이며, 판정마다 민감한 프로필 값 전체를 복제하지 않는다.

- `user_id` PK/FK
- `date_of_birth`
- `residence_region_code` — 시·군·구 행정 코드
- `employment_status` — 재직·구직·학생·자영업·기타·모름
- `personal_annual_gross_income`, `personal_income_reference_year` — 선택 입력
- `household_annual_gross_income`, `household_size`, `household_income_reference_year` — 필요할 때 추가 입력
- 선택 정보의 입력 상태를 `NOT_ANSWERED`, `PROVIDED`, `UNKNOWN`, `DECLINED`처럼 구분해 불필요한 반복 질문을 막는 안을 권장
- `profile_revision`, `updated_at`

재직 기간·근로시간 등은 정책이 실제 요구할 때만 명시적 타입으로 추가한다. 임의 속성을 무제한 JSON으로 저장하지 않는다.

### `regions`

행정구역 코드와 부모 지역 코드를 보관하는 참조 데이터다. 사용자는 시·군·구 코드를 저장한다. 정책 적용 지역은 전국/지정 지역 등 범위 유형과 지역 목록으로 표현한다.

### `policies`

출처별 레코드가 합쳐지는 내부의 안정적인 정책 식별자다. 사용자 관심 저장과 신청 기록은 이 ID를 참조한다.

- `id`, `created_at`, `archived_at` 등 내부 관리 필드
- 외부 정책 ID를 이 테이블의 단일 식별자로 사용하지 않는다.

### `policy_sources`

정책별 공식 원천을 관리한다.

- `id`, `policy_id` FK
- `source_code`, nullable `external_policy_id`, `source_url`, `last_checked_at`
- 수집 방식·원천 공개일 등은 실제 데이터 수집 요구가 확인된 뒤 추가
- 제약: 외부 ID가 있는 경우 `(source_code, external_policy_id)` unique
- 출처 ID가 없거나 같은 정책의 중복이 의심되면 제목만으로 자동 병합하지 않고 수동 연결/검토한다.

### `policy_versions`

정책 내용의 불변 버전 스냅샷이다. 정책명, 설명, 기관, 신청 기간·방법·URL, 지원 내용, 등록 시각 등의 필드를 포함한다. 정책 상태 컬럼은 두지 않는다. 모집 예정·모집 중·마감은 신청 시작일·종료일과 오늘 날짜로 조회 시 계산하고, 사업 종료는 `policies.archived_at`으로 표현한다. 상시 모집 등은 신청 기간 유형 필드로 표현한다(값은 구현 전에 확정). 출처의 최종 확인 시각은 `policy_sources.last_checked_at`에 둔다.

- `id`, `policy_id` FK, `version_no`, `created_at`
- 제약: `(policy_id, version_no)` unique
- 버전의 출처 연결과 주 출처는 버전별 조인 관계로 관리한다.
- 실질 변경이 없는 수집은 새 버전을 만들지 않는다. 이미 적용된 migration처럼 기존 정책 버전도 수정하지 않고 새 버전을 추가한다.

### `policy_version_sources`

정책 버전이 근거로 삼는 출처를 연결한다. 하나의 버전이 여러 출처를 참조하고, 출처별 원문·확인일을 유지한다.

- `policy_version_id` FK, `policy_source_id` FK, `is_primary`
- 제약: `(policy_version_id, policy_source_id)` unique; 버전마다 주 출처는 최대 하나
- 상충하는 출처 처리(2026-11-15 확정): 출처 우선순위(코드·설정값)로 주 출처를 정하고, 설명 등 판단에 영향 없는 필드는 주 출처 값을 쓴다. 자격·신청 기간·서류처럼 판단에 영향을 주는 필드가 출처 간 다르면 충돌로 표시하고 해당 자격 조건은 `manual_review_required`로 저장해 `MANUAL_REVIEW`로 판정한다. 사용자에게 출처 링크와 함께 공식 공고 확인을 안내한다. 충돌 기록 위치(플래그 또는 충돌 테이블)와 검수 큐는 수집 방식을 정할 때 확정한다.

### `policy_version_region_targets`

버전별 적용 지역을 관리한다. `NATIONWIDE`, `INCLUDED_REGIONS`, `EXCLUDED_REGIONS`처럼 범위를 구분하고, 특정 지역 목록은 행정 코드 FK로 둔다. 지역 코드의 상위 관계를 따라 시·도 정책과 시·군·구 프로필을 비교한다.

### `eligibility_rule_groups` / `eligibility_conditions`

규칙 그룹은 자기 자신을 부모로 참조해 중첩 트리를 만든다. 각 그룹은 `AND` 또는 `OR` 연산자를 갖는다. 조건은 그룹의 leaf로, 임의 SQL이나 코드가 아니라 허용된 속성·연산자·형식화된 값으로 저장한다.

- 그룹: `id`, `policy_version_id`, nullable `parent_group_id`, `operator`, `sort_order`; 버전마다 root 그룹 하나를 두고 부모 그룹은 같은 버전에 속하게 하며 순환 참조를 금지한다.
- 조건: `id`, `group_id`, `attribute_code`, `comparison_operator`, 형식화된 비교값, `reference_date_rule`, `source_excerpt`, `manual_review_required`
- 연령 조건에는 신청 시작일·마감일 등 정책의 기준일을 저장한다. 기준일을 공식 출처에서 확인할 수 없으면 자동 판정 대신 `NEEDS_REVIEW`로 처리한다.
- 소득 조건에는 개인/가구 기준, 세전·연소득 기준, 기준 연도·가구원 수 등 비교에 필요한 척도를 표현한다. 현재 사용자 프로필과 기준이 다르면 필요한 정보를 요청하고, 기준 자체가 불명확하면 확인 대상으로 둔다.

### `eligibility_assessments` / `assessment_condition_results`

평가 이력은 사용한 정책 버전과 프로필 revision을 고정해 보존한다.

- 평가: `id`, `user_id`, `policy_version_id`, `profile_revision`, `result_status`, `evaluated_at`
- 조건 결과: `assessment_id`, `eligibility_condition_id`, `result` (`SATISFIED`, `FAILED`, `UNKNOWN`, `MANUAL_REVIEW`), 안전한 `reason_code`와 설명
- 결과 설명에 실제 생년월일·소득 금액 등 민감한 입력값을 복사하지 않는다.
- 집계 규칙: OR 대안 중 하나가 모두 충족되면 `ELIGIBLE`; 모든 대안이 확실히 실패하면 `INELIGIBLE`; 미확인·수동 검토가 결과를 바꿀 수 있으면 `NEEDS_REVIEW`.

### `saved_policies`

`user_id`, `policy_id`, `created_at`을 보유한다. 제약 `(user_id, policy_id)` unique. 저장은 특정 버전이 아닌 안정적인 정책 ID에 연결한다.

### `policy_checklist_items`

정책 버전에 명시된 공식 서류·절차 템플릿이다. 항목 유형, 설명, 필수 여부, 정렬 순서를 둔다. 사용자 개인 항목은 MVP에서 제외한다.

### `policy_applications` / `application_status_history`

신청 시도마다 한 행을 만든다. 정책 ID와 시작 당시의 `policy_version_id`를 함께 보존한다. 사용자·정책 조합에 unique 제약을 두지 않아 재신청을 지원한다.

- 신청: 현재 상태, `created_at`, `submitted_at` 등
- 상태 이력: 이전 상태, 새 상태, 변경 시각, 변경 주체
- 상태(확정): `PREPARING`(준비 중), `SUBMITTED`(제출함), `APPROVED`(선정), `REJECTED`(탈락), `WITHDRAWN`(제출 전후 불문 사용자가 중단·철회). 사용자가 수동으로 기록하며 YouthMate가 제출을 확인한 값이 아니다.
- 허용 전이: `PREPARING`→`SUBMITTED`/`WITHDRAWN`; `SUBMITTED`→`APPROVED`/`REJECTED`/`WITHDRAWN`/`PREPARING`(정정); `APPROVED`·`REJECTED`→`SUBMITTED`(정정만); `WITHDRAWN`은 종료(재시도는 새 신청 기록). 정정을 포함한 모든 전이를 상태 이력에 기록한다.
- 전이 검사는 서비스 코드의 허용 전이 표와 단위 테스트로 보장한다. DB는 상태값만 `CHECK`로 제한하고 트리거는 쓰지 않는다.

### `application_checklist_progress`

신청과 해당 정책 버전 체크리스트 항목의 조합별 진행 상태와 완료 시각을 둔다. 정책 공고 버전이 바뀌어도 기존 신청의 체크리스트는 당시 버전에 남는다.

## 4. 삭제·무결성·조회 원칙

- 계정 삭제는 모든 사용자 소유 데이터와 인증 연결을 삭제한다. 정책·출처·버전 같은 공용 데이터는 유지한다.
- 사용자 삭제는 사용자 프로필·인증 수단·이메일 토큰·관심 저장·평가와 조건별 결과·신청·상태 이력·체크리스트 진행을 함께 삭제한다. cascade 경로를 migration에 명시하고, 공용 정책·출처·버전은 사용자 삭제에 따라 지워지지 않게 한다.
- 정책 버전과 규칙/체크리스트 템플릿은 생성 후 불변으로 취급한다. 이미 참조되는 정책은 물리 삭제보다 `archived_at` 같은 상태로 보존한다.
- `(user_id, policy_id)` 관심 저장, `(policy_id, version_no)`, `(provider, provider_subject)` 및 외부 출처 ID에 unique 제약을 둔다.
- 평가 조회는 `(user_id, evaluated_at)` 및 `(user_id, policy_version_id)`를, 신청 목록은 `(user_id, created_at)`을 우선 색인 후보로 둔다. 실제 쿼리와 데이터량을 확인해 확정한다.
- JPA가 일반 생성·수정·삭제를 소유한다. MyBatis는 정책 탐색·복잡한 JOIN·집계의 조회 전용이며, 같은 테이블을 두 기술이 함께 수정하지 않는다.
- Flyway migration SQL이 스키마 변경의 유일한 기준이다. Hibernate는 `validate`로 불일치를 확인한다. 이미 공유·적용한 migration은 수정하지 않고 후속 migration을 추가한다.

## 5. 아직 코드화 전에 다시 확인할 항목

1. 로그인 JWT 구조(액세스/리프레시 토큰 저장·폐기 방식)와 요청 횟수 제한 저장소(Redis 범위). 이메일 인증·재설정 흐름은 확정
2. 출처 충돌의 기록 위치(플래그 또는 충돌 테이블)와 검수 큐 (처리 규칙은 확정, 수집 방식 결정 때 함께 정함)
3. 연소득과 가구 소득이 아닌 보험료 등 기준을 요구하는 정책의 MVP 처리 범위
4. 지원 서류·신청 절차의 원문 출처와 버전별 표시 방법
5. 개인정보 암호화·접근권한·백업에서 삭제 완료까지의 보존 기간
6. 정책/평가/신청 API 명세 (상태 코드와 PK는 확정; PK는 `BIGINT`로 확정, API도 같은 ID 사용. 사용자 소유 데이터는 항상 로그인 사용자 소유권 조건으로 조회하며, 외부 비공개 ID가 필요해지면 `public_id`를 후속 migration으로 추가)

위 항목은 ERD 관계를 시작하는 것을 막지는 않지만, 해당 기능을 구현하기 전에 결정해야 한다. 특히 보존 기간과 소득 판정 기준이 불명확하면 민감정보를 불필요하게 저장하지 말고 해당 조건을 `NEEDS_REVIEW`로 처리한다.

## 6. 구현 순서 제안

1. 이 ERD의 테이블/관계와 아직 미정인 항목을 검토한다.
2. 승인 후 `V1__create_core_schema.sql` 같은 첫 Flyway migration을 작성한다.
3. JPA 엔티티와 쓰기 흐름을 구현하고 Hibernate `validate`로 일치 여부를 확인한다.
4. 필요한 복잡 조회만 MyBatis mapper로 추가한다.
5. 정책 버전과 조건 평가의 테스트 케이스는 구현 단계에서 별도 요청/검토 후 작성한다.

이 문서는 검토용 초안이며, SQL이나 애플리케이션 테이블은 아직 생성하지 않았다.
