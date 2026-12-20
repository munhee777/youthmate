# 청년핏 ERD 초안

> 상태: 개념 설계 승인(2026-11-15) — 일부 테이블의 세부 컬럼은 V1 SQL 초안 검토에서 확정. V1~V16 적용
> 기준: MVP 범위와 확정한 제품·데이터 원칙

## 1. 설계 목표와 확정 사항

- 사용자는 프로필을 한 번 작성해 알고 있는 정책뿐 아니라 모르는 정책도 탐색한다. 정보가 부족한 정책도 후보에서 숨기지 않고 `NEEDS_REVIEW`로 표시한다. 여러 정책에 공통으로 필요한 보완 정보는 프로필에서 묶어 안내한다.
- 프로필 기본 정보는 생년월일, 시·군·구(`regions`), 현재 취업 상태다. 상세 주소는 저장하지 않는다. 개인 연소득은 선택 입력이며 세전 금액과 기준 연도를 함께 둔다. 가구 소득과 가구원 수는 정책이 요구할 때만 추가로 받는다.
- 프로필 값을 모름·미입력한 경우 자격을 단정하지 않는다. 지원 자격에 필요한 기준일, 소득 기준 등 원문이 모호하면 자동 탈락시키지 않고 확인 대상으로 남긴다.
- 인증은 이메일·비밀번호, Kakao, Google을 지원한다. 로그인 수단을 사용자 계정과 별도 연결하고, 같은 이메일만으로 자동 병합하지 않는다. 기존 계정에 로그인한 사용자가 새 수단을 명시적으로 연결한다.
- 하나의 내부 정책은 여러 공식 출처와 연결될 수 있다. 정책의 자격·기간·서류·지원 내용처럼 판단에 영향을 주는 변경에만 새 버전을 만든다. 확인일만 바뀌면 버전을 새로 만들지 않는다.
- 자격 규칙은 중첩 AND/OR 그룹과 조건으로 표현한다. 평가 결과는 `ELIGIBLE`, `INELIGIBLE`, `NEEDS_REVIEW`로 구분한다.
- 신청은 시도마다 별도 기록으로 만들고, 이전 신청과 상태 변경 이력을 보존한다. 체크리스트는 해당 정책 버전의 공식 서류·절차만 포함하고, 진행 상태는 신청별로 분리한다. 실제 신청 제출은 사용자가 직접 한다.
- 계정 삭제 시 프로필, 인증 수단, 이메일 토큰, 동의 이력, 관심 정책, 자격 판정, 신청·체크리스트 이력을 함께 삭제한다. 공용 정책·출처 정보는 유지한다.
- 모든 상태·코드 컬럼은 `VARCHAR`에 영문 대문자 코드를 저장하고 `CHECK` 제약으로 허용 값을 제한한다. JPA는 `@Enumerated(EnumType.STRING)`을 쓰며, 값을 바꿀 때 자바 enum과 Flyway의 `CHECK` 변경 migration을 함께 수정한다. PG 네이티브 ENUM, 참조 테이블, 숫자 코드는 쓰지 않는다. 예외: 판정 설명용 키인 `assessment_condition_results.reason_code`는 `CHECK` 없이 자바 enum으로만 관리한다.
- 일반 데이터 쓰기는 JPA가 담당하고, MyBatis는 복잡한 조회·JOIN·집계 전용이다. Flyway SQL migration이 스키마 변경의 기준이며 Hibernate는 스키마 검증만 한다.

## 2. 관계 초안

```mermaid
erDiagram
    USERS ||--o{ USER_AUTH_IDENTITIES : authenticates_with
    USER_AUTH_IDENTITIES ||--o{ AUTH_EMAIL_TOKENS : issues
    USERS ||--|| USER_PROFILES : has
    USERS ||--o{ USER_CONSENTS : agrees_to
    REGIONS ||--o{ REGIONS : contains
    REGIONS ||--o{ USER_PROFILES : residence_of
    REGIONS ||--o{ POLICY_VERSION_REGION_TARGETS : targeted_by
    USERS ||--o{ SAVED_POLICIES : saves
    POLICIES ||--o{ SAVED_POLICIES : saved_as
    POLICIES ||--o{ POLICY_VERSIONS : has
    POLICIES ||--o{ POLICY_SOURCES : cited_by
    POLICIES ||--o{ POLICY_CATEGORIES : grouped_as
    POLICY_VERSIONS ||--o{ POLICY_VERSION_SOURCES : supported_by
    POLICY_SOURCES ||--o{ POLICY_VERSION_SOURCES : cited_as
    POLICY_VERSIONS ||--o{ POLICY_VERSION_REGION_TARGETS : applies_in
    POLICY_VERSIONS ||--o{ ELIGIBILITY_RULE_GROUPS : defines
    ELIGIBILITY_RULE_GROUPS ||--o{ ELIGIBILITY_RULE_GROUPS : nests
    ELIGIBILITY_RULE_GROUPS ||--o{ ELIGIBILITY_CONDITIONS : contains
    ELIGIBILITY_CONDITIONS ||--o{ ELIGIBILITY_CONDITION_VALUES : lists
    USERS ||--o{ ELIGIBILITY_ASSESSMENTS : receives
    POLICY_VERSIONS ||--o{ ELIGIBILITY_ASSESSMENTS : assessed_against
    ELIGIBILITY_ASSESSMENTS ||--o{ ASSESSMENT_CONDITION_RESULTS : explains
    ELIGIBILITY_CONDITIONS ||--o{ ASSESSMENT_CONDITION_RESULTS : evaluated_as
    USERS ||--o{ POLICY_APPLICATIONS : manages
    POLICY_VERSIONS ||--o{ POLICY_APPLICATIONS : started_under
    POLICY_APPLICATIONS ||--o{ APPLICATION_STATUS_HISTORY : changes
    POLICY_VERSIONS ||--o{ POLICY_CHECKLIST_ITEMS : defines
    POLICY_APPLICATIONS ||--o{ APPLICATION_CHECKLIST_PROGRESS : tracks
    POLICY_CHECKLIST_ITEMS ||--o{ APPLICATION_CHECKLIST_PROGRESS : checked
    POLICY_APPLICATIONS ||--o{ APPLICATION_DRAFTS : drafts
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
- 제약: `(provider, provider_subject)` unique; `(user_id, provider)` unique(사용자당 제공자별 로그인 수단은 하나); 로컬 이메일은 앞뒤 공백 제거·소문자 정규화 후 `LOCAL`에만 걸리는 부분 unique 인덱스
- `LOCAL`의 `provider_subject`는 사용자 ID다(이메일을 바꿔도 식별자가 변하지 않게 한다).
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

### `user_consents`

개인정보 수집·이용과 이용약관 동의 이력이다(2026-11-15 확정).

- `id`, `user_id` FK
- `consent_type` — `TERMS_OF_SERVICE`, `PRIVACY_COLLECTION`, `AI_TRANSFER`(V12) (문자열 + `CHECK`; 선택 동의는 값을 추가해 확장)
- `document_version` — 동의한 약관 버전(예: `2026-11-15`). 약관 본문은 DB가 아니라 코드·문서로 관리한다.
- `consented_at`, `withdrawn_at`
- 약관이 개정돼 재동의를 받으면 행을 추가해 이전 이력을 보존한다.
- 사용자 삭제 시 함께 삭제한다. 법령상 보관이 필요한지는 개인정보 보존 기간 결정에서 재검토한다.

### `user_profiles`

자격 분석에 필요한 사용자 제공 정보다. `profile_revision`은 프로필 변경 후 과거 판정이 최신 정보 기준인지 구별하는 번호이며, 판정마다 민감한 프로필 값 전체를 복제하지 않는다.

- `user_id` PK/FK
- `date_of_birth`
- `residence_region_id` — `regions` FK (시·군·구 수준)
- `employment_status` — 재직·구직·학생·자영업·기타·모름
- `personal_annual_gross_income`, `personal_income_reference_year` — 선택 입력
- `household_annual_gross_income`, `household_income_reference_year`, `household_size` — 필요할 때 추가 입력
- 입력 상태(확정): `personal_income_status`(개인 소득·기준 연도), `household_income_status`(가구 소득·기준 연도), `household_size_status`(가구원 수). 값은 `NOT_ANSWERED`, `PROVIDED`, `UNKNOWN`, `DECLINED`(문자열 + `CHECK`). `PROVIDED`일 때만 해당 값이 있어야 하고 나머지 상태에서는 NULL이다. 모름과 거부를 구분해 보완 안내와 반복 질문 억제에 쓰며, 판정 결과는 둘 다 `NEEDS_REVIEW`다.
- 학력·혼인(V5, 2026-11-23, 선택 입력): `education_status`+`education_level`(`BELOW_HIGH_SCHOOL`, `HIGH_SCHOOL_ENROLLED`, `HIGH_SCHOOL_GRADUATING`, `HIGH_SCHOOL_GRADUATE`, `UNIVERSITY_ENROLLED`, `UNIVERSITY_GRADUATING`, `UNIVERSITY_GRADUATE`, `GRADUATE_SCHOOL`, `OTHER` — 온통청년 학력 코드와 1:1), `marriage_status`+`marriage`(`SINGLE`, `MARRIED`, `OTHER`=이혼·사별 등). 입력 상태 4종과 `PROVIDED`일 때만 값이 있는 규칙은 소득과 같다.
- 생년월일과 거주 지역은 온보딩 필수 입력이라 상태 컬럼이 없다. 취업 상태는 값 목록에 `모름`이 있어 상태 컬럼을 두지 않는다.
- 성별(V10, 2026-12-03, 선택 입력): `gender_status`+`gender`(`MALE`, `FEMALE` — 정부24 성별 코드와 1:1). 입력 상태 4종과 `PROVIDED`일 때만 값이 있는 규칙은 학력·혼인과 같다. AI 신청서 초안에는 보내지 않는다.
- 취업 상태 추가 해당 항목(V11, 2026-12-03, 선택 입력): 대표 상태 `employment_status`는 그대로 두고, 겹칠 수 있는 항목(`FREELANCER`·`DAILY_WORKER`·`SHORT_TERM_WORKER`·`FOUNDER`(예비창업자 포함)·`FARMER`)을 `employment_extras_status`(입력 상태 4종, 기본 `NOT_ANSWERED`)와 하위 테이블 `user_profile_employment_extras`(`user_id` FK `ON DELETE CASCADE`, `extra_code`, PK `(user_id, extra_code)`)에 둔다. `PROVIDED`에 항목이 없으면 "해당 없음"이고, 행은 `PROVIDED`일 때만 둔다. 판정은 대표 상태 + 추가 항목의 집합으로 한다. AI 신청서 초안에는 보내지 않는다.
- 특화 대상 해당 항목(V13, 2026-12-08, 선택 입력): 중소기업 재직(`SME_EMPLOYEE`)·군 복무 중(`SOLDIER`)을 `special_targets_status`(입력 상태 4종, 기본 `NOT_ANSWERED`)와 하위 테이블 `user_profile_special_targets`(`user_id` FK `ON DELETE CASCADE`, `target_code`, PK `(user_id, target_code)`)에 둔다. 규칙은 취업 상태 추가 해당 항목과 같다(`PROVIDED`에 항목이 없으면 "해당 없음", 행은 `PROVIDED`일 때만). AI 신청서 초안에는 보내지 않는다.
- `profile_revision`, `updated_at`

재직 기간·근로시간 등은 정책이 실제 요구할 때만 명시적 타입으로 추가한다. 임의 속성을 무제한 JSON으로 저장하지 않는다.

### `regions`

법정동 코드 기반의 행정구역 참조 데이터다(2026-11-15 확정). 사용자는 시·군·구를 저장하고, 정책은 시·도 또는 시·군·구를 지정한다. 정책 적용 지역은 전국/지정 지역 등 범위 유형과 지역 목록으로 표현한다.

- `id`(대리 키), `code`(법정동 코드, unique), `name`, `level`(`SIDO`, `SIGUNGU`; 문자열 + `CHECK`), `parent_id` FK(자기 참조)
- 코드는 행정구역 개편으로 바뀔 수 있어 코드를 PK로 쓰지 않는다. 코드가 바뀌면 값 갱신 migration으로 처리하고 코드 이력은 관리하지 않는다.
- 초기 데이터는 `V2__insert_regions.sql`로 적재했다(2026-11-16). 출처는 공공데이터포털 "국토교통부_법정동코드"(원천: 행정표준코드관리시스템, 2026-09-29 기준)이며, 현존 코드만 시·도 16개와 시·군·구 230개를 넣는다. 일반구(예: 수원시 장안구)는 넣지 않고 상위 시를 `SIGUNGU`로 둔다. 단층 도시인 세종은 원본에 시·도 코드가 없어 `3600000000`을 보충하고 원본 `3611000000`을 그 아래 `SIGUNGU`로 둔다. 시·군·구 `name`은 시·도명을 뺀 짧은 이름이다. 이후 행정구역 개편은 후속 migration으로 반영한다. 수집 출처(온통청년)의 정확한 파라미터명과 자릿수는 수집 구현 시 공공데이터포털 명세로 재확인한다.

### `policies`

출처별 레코드가 합쳐지는 내부의 안정적인 정책 식별자다. 사용자 관심 저장과 신청 기록은 이 ID를 참조한다.

- `id`, `created_at`, `archived_at` 등 내부 관리 필드
- 외부 정책 ID를 이 테이블의 단일 식별자로 사용하지 않는다.

### `policy_categories`

정책을 둘러보기용 분류로 묶는다(V7, 2026-11-24). 자격 판정에 쓰지 않는 분류라 버전이 아니라 정책에 붙이고, 수집할 때마다 출처 값으로 다시 맞춘다(버전 해시에 넣지 않음 — 넣으면 분류만 바뀌어도 새 버전이 생기고, 빼고 버전에 두면 옛 분류가 남는다).

- `policy_id` FK, `category_code`(`JOB`, `HOUSING`, `EDUCATION`, `WELFARE_CULTURE`, `PARTICIPATION`; 문자열 + `CHECK`)
- 제약: PK `(policy_id, category_code)`. 한 정책이 여러 분류를 가질 수 있다.
- 온통청년 대분류(`lclsfNm`)를 콤마로 나눠 정리: 일자리→`JOB`, 주거→`HOUSING`, 교육·교육･직업훈련→`EDUCATION`, 복지문화·금융･복지･문화→`WELFARE_CULTURE`, 참여권리·참여･기반→`PARTICIPATION`. 모르는 값·빈 값은 버린다. 기존 정책은 V7에서 `raw_payload`로 백필.

### `policy_sources`

정책별 공식 원천을 관리한다.

- `id`, `policy_id` FK
- `source_code`, nullable `external_policy_id`, `source_url`, `last_checked_at`
- `source_code`는 정책을 만든 기관이 아니라 정보를 가져온 곳이다: `YOUTH_CENTER`(온통청년), `GOV24`, `BOKJIRO`, `WORK24`, `HOUSING_FUND`(주택도시기금), `LOCAL_GOVERNMENT`, `MANUAL` (문자열 + `CHECK`)
- 수집 방식·원천 공개일 등은 실제 데이터 수집 요구가 확인된 뒤 추가
- 제약: 외부 ID가 있는 경우 `(source_code, external_policy_id)` unique
- 출처 ID가 없거나 같은 정책의 중복이 의심되면 제목만으로 자동 병합하지 않고 수동 연결/검토한다.
- 원본 값이 원문과 다르거나 신청자 나이가 아닌 경우는 수집할 때 바로잡거나 확인 필요로 둔다(2026-12-20): 서산시 기관이 준 태안군 코드는 서산시로, 자녀 나이·자립준비청년의 20세 이하 상한·34~99세는 `OTHER`로, 지원대상이 "부 또는 모"인 정부24의 여성 표시는 조건에서 뺀다. 상시 모집은 사업 종료일이 지나면 `CLOSED`다. 종료일이 지난해 12월 31일이면 해마다 이어지는 사업이 많아 그해 동안은 `TO_BE_ANNOUNCED`(기간 미정)로 둔다.
- 같은 출처의 재등록(제목·기관·지원 내용이 모두 같음)은 병합하지 않고 목록 조회에서 가장 나중에 등록된 것만 보인다(2026-12-19, [ADR-0005](adr/0005-source-merging-and-conflicts.md)).

- V9(2026-11-30): `age_conflict`, `period_conflict`(`BOOLEAN NOT NULL DEFAULT false`). 버전 없이 붙은 추가 출처가 주 출처의 현재(최신) 버전과 다르면 켠다. 추가 출처를 수집할 때마다 다시 계산하고, 오래 안 보인 출처의 값은 끈다. 나이: 두 출처에 모두 있는 같은 쪽 경계가 2살 이상 다름(1살은 경계 확인 필요 규칙이 담당). 기간: 둘 다 `FIXED_PERIOD`인데 시작일이나 종료일이 다름. 나이 충돌이면 판정에서 나이 조건을 `MANUAL_REVIEW`(`SOURCE_CONFLICT`)로 본다. 기간 충돌은 판정을 바꾸지 않고 상세 화면 안내만 한다.
- V3(2026-11-19): `raw_payload`(JSONB, 최신 원본 1개, 담당자 실명 제거), `content_hash`(판단 영향 필드 SHA-256, 바뀔 때만 새 버전), `source_modified_at`(출처 수정 시각) 추가. `last_checked_at`은 마지막으로 응답에서 본 시각이며 전체 동기화가 끝났을 때 3일 넘게 안 보이면 정책을 보관한다.
### `policy_versions`

정책 내용의 불변 버전 스냅샷이다. 아래 컬럼을 가진다. 정책 상태 컬럼은 두지 않는다. 모집 예정·모집 중·마감은 신청 시작일·종료일과 오늘 날짜로 조회 시 계산하고(신청 기간 유형이 `TO_BE_ANNOUNCED`면 날짜가 없으므로 모집 예정이 아니라 별도 상태 `기간 미정`, 2026-12-03),, 사업 종료는 `policies.archived_at`으로 표현한다. 상시 모집은 신청 기간 유형 `ALWAYS_OPEN`으로 표현한다. 출처의 최종 확인 시각은 `policy_sources.last_checked_at`에 둔다.

- `id`, `policy_id` FK, `version_no`(INT), `created_at`(`TIMESTAMPTZ`)
- `title`(VARCHAR(300), 필수), `description`(TEXT), `support_content`(TEXT), `agency_name`(VARCHAR(200); 기관 테이블은 두지 않음)
- `region_scope_type` — `NATIONWIDE`, `INCLUDED_REGIONS`, `EXCLUDED_REGIONS`, `UNSPECIFIED`(지역 정보 불명확 → `NEEDS_REVIEW`); 문자열 + `CHECK`. 범위 유형은 버전당 하나라 이 컬럼에 두고, 지역 목록만 `policy_version_region_targets`에 둔다(2026-11-15 V1 초안 검토에서 변경).
- `application_period_type` — `FIXED_PERIOD`(기간 지정), `ALWAYS_OPEN`(상시), `TO_BE_ANNOUNCED`(미정), `CLOSED`(날짜 없이 마감으로만 오는 공고, V3); 문자열 + `CHECK`
- `application_start_date`, `application_end_date`(`DATE`) — `CHECK`: `FIXED_PERIOD`이면 둘 다 필수, 나머지 유형은 NULL. 회차가 바뀌면 새 버전으로 기록하고, 여러 회차가 동시에 공고되면 가장 가까운 회차만 기록한다(필요 시 회차 하위 테이블을 후속 migration으로 추가).
- `application_method`(TEXT), `application_url`(VARCHAR(2000))
- 불변 스냅샷이므로 `updated_at`은 없다. 정책 분류·태그는 검색 설계 때, 지원 금액 등 정형 데이터는 MVP 이후에 다룬다.
- 제약: `(policy_id, version_no)` unique
- 버전의 출처 연결과 주 출처는 버전별 조인 관계로 관리한다.
- 실질 변경이 없는 수집은 새 버전을 만들지 않는다. 이미 적용된 migration처럼 기존 정책 버전도 수정하지 않고 새 버전을 추가한다.

### `policy_version_sources`

정책 버전이 근거로 삼는 출처를 연결한다. 하나의 버전이 여러 출처를 참조하고, 출처별 원문·확인일을 유지한다.

- `policy_version_id` FK, `policy_source_id` FK, `is_primary`
- 제약: `(policy_version_id, policy_source_id)` unique; 버전마다 주 출처는 최대 하나
- 수집기는 새 버전마다 해당 출처를 주 출처로 연결한다. 다른 출처가 만든 정책에 붙은 추가 출처(정부24→온통청년 정책, 2026-11-28)는 버전 연결 없이 `policy_sources` 행만 두며, 내용·버전·보관은 주 출처가 정한다. 상세 화면 출처 목록은 정책의 모든 출처를 보여 준다. 연결을 빠뜨렸던 기존 버전은 V6(데이터 전용, 2026-11-24)로 같은 정책의 온통청년 출처에 연결했다.
- 상충하는 출처 처리(2026-11-15 확정): 출처 우선순위(코드·설정값)로 주 출처를 정하고, 설명 등 판단에 영향 없는 필드는 주 출처 값을 쓴다. 자격·신청 기간·서류처럼 판단에 영향을 주는 필드가 출처 간 다르면 충돌로 표시하고 해당 자격 조건은 `manual_review_required`로 저장해 `MANUAL_REVIEW`로 판정한다. 사용자에게 출처 링크와 함께 공식 공고 확인을 안내한다. 2026-11-30 확정: 충돌은 `policy_sources` 플래그(V9)로 기록한다. 버전 내용은 바꾸지 않고 판정할 때 플래그를 읽는다. 충돌 테이블과 검수 큐는 두지 않는다.

### `policy_version_region_targets`

버전별 적용 지역 목록이다(`id`, `policy_version_id` FK, `region_id` FK, `(policy_version_id, region_id)` unique). 범위 유형은 `policy_versions.region_scope_type`에 있고, 행은 유형이 `INCLUDED_REGIONS`·`EXCLUDED_REGIONS`일 때만 둔다(서비스 코드에서 검증). 지역의 상위 관계(`parent_id`)를 따라 시·도 정책과 시·군·구 프로필을 비교한다.

### `eligibility_rule_groups` / `eligibility_conditions`

규칙 그룹은 자기 자신을 부모로 참조해 중첩 트리를 만든다. 각 그룹은 `AND` 또는 `OR` 연산자를 갖는다. 조건은 그룹의 leaf로, 임의 SQL이나 코드가 아니라 허용된 속성·연산자·형식화된 값으로 저장한다.

- 그룹: `id`, `policy_version_id`, nullable `parent_group_id`, `logical_operator`(`AND`/`OR`; SQL 키워드와 겹치지 않게 `operator`에서 이름 변경), `sort_order`; 버전마다 root 그룹 하나를 두고 부모 그룹은 같은 버전에 속하게 하며 순환 참조를 금지한다. DB는 root 하나(`parent_group_id IS NULL`에 걸리는 부분 unique 인덱스)와 부모의 동일 버전(`(parent_group_id, policy_version_id)` 복합 FK)만 보장하고, 순환 방지는 서비스 코드와 테스트로 보장한다.
- 조건: `id`, `group_id` FK, `attribute_code`(`AGE`, `EMPLOYMENT_STATUS`, `EDUCATION_LEVEL`·`MARITAL_STATUS`(V5), `GENDER`(V10), `SPECIAL_TARGET`(V13), `PERSONAL_ANNUAL_INCOME`, `HOUSEHOLD_ANNUAL_INCOME`, `HOUSEHOLD_SIZE`, `OTHER`; 문자열 + `CHECK`), `comparison_operator`(`EQ`, `GTE`, `LTE`, `BETWEEN`, `IN`; `OTHER`일 때만 NULL), `value_number`, `value_number_upper`(`BETWEEN` 상한), `reference_date_rule`, `reference_date`, `source_excerpt`, `manual_review_required`, `sort_order`
- 취업 상태 조건(`EMPLOYMENT_STATUS`)의 값 코드에는 V11부터 추가 해당 항목 코드(`FREELANCER` 등 5개)도 들어간다. 사용자가 추가 항목에 답하지 않았으면(`NOT_ANSWERED` 등) 이 코드가 걸린 조건은 미충족이 아니라 `UNKNOWN`(확인 필요)이다.
- 특화 대상 조건(`SPECIAL_TARGET`, V13)은 `IN`만 쓰고 값은 `SME_EMPLOYEE`·`SOLDIER`다. 온통청년 특화 대상 코드는 "이 중 하나"라는 뜻이라 여성→`GENDER IN (FEMALE)`, 농업인→`EMPLOYMENT_STATUS IN (FARMER)`, 중소기업·군인→`SPECIAL_TARGET`으로 옮긴 조건과 원문 `OTHER`를 `OR`로 묶는다. 해당하면 충족, 해당하지 않거나 답하지 않았으면 `OTHER`가 남아 확인 필요이며 미충족으로 확정하지 않는다(원문의 중소기업이 채용·지원 대상 기업을 뜻하는 경우가 있어서). 기초생활수급자·한부모가정·장애인·지역인재·기타는 옮기지 않는다.
- 속성별 허용 연산자를 `CHECK`로 강제한다: 코드 목록 속성(취업 상태·학력·혼인·성별·특화 대상)은 `IN`만, 숫자 속성은 `EQ`/`GTE`/`LTE`/`BETWEEN`만. 수집 변환은 넓히는 쪽으로만: 학력은 `OR(IN 정책 코드, AND(IN 애매한 이웃, OTHER 원문))`이며 이웃은 `OTHER`(기타)와, 정책이 대학 졸업을 허용하면 석·박사. 정책 코드에 "기타"가 섞이면 취업 상태처럼 `OR(IN 정책 코드, OTHER 원문)`으로 두어 목록에 없는 학력도 미충족으로 확정하지 않는다.
- `OTHER`: 현재 속성으로 표현할 수 없는 조건(예: 무주택 세대주)을 숨기지 않기 위한 속성이다. 연산자·값 없이 원문(`source_excerpt`)과 `manual_review_required`가 필수이며 판정은 항상 `MANUAL_REVIEW`다. 정식 속성이 생기면 옮긴다.
- 코드 목록 값(`IN` 등)은 하위 테이블 `eligibility_condition_values`(`id`, `condition_id` FK, `value_code`)에 한 줄씩 둔다. 숫자 조건은 `value_number`를 쓰고 `CHECK`로 연산자와 값 조합을 검증한다(예: `BETWEEN`은 두 값 모두 필요).
- 지역은 이 표가 아니라 `policy_version_region_targets`에서 버전 단위로 처리하므로 항상 나머지 규칙과 AND로 묶인다. 기준 중위소득 비율 조건은 V1에서 제외하고 절대 금액 조건만 지원한다. 새 속성은 `CHECK` migration, 자바 enum, 판정 코드를 함께 추가한다.
- 나이 조건의 기준일(`reference_date_rule`, 나이 조건에만 필수): `APPLICATION_START_DATE`, `APPLICATION_END_DATE`, `EVALUATION_DATE`, `FIXED_DATE`(+`reference_date`; "공고일 기준", "연말 기준" 등), `UNSPECIFIED`(기준일 불명확 → `MANUAL_REVIEW`), `EVALUATION_DATE_WITH_MARGIN`(V3, 기준일을 주지 않는 수집 데이터: 오늘 나이로 판정하되 경계에서 1살 이내는 `MANUAL_REVIEW`). 참조할 날짜가 없으면(예: 상시 모집인데 마감일 기준) 서비스 코드에서 `MANUAL_REVIEW`로 처리한다.
- 소득 조건은 속성 코드로 개인/가구를 구분하고 세전 연소득(원)과 비교한다. 기준 연도 규칙은 스키마에 두지 않고, 프로필의 소득 기준 연도가 너무 오래됐으면(예: 전년도보다 이전) 판정 코드에서 `UNKNOWN`으로 처리하고 갱신을 안내한다.
- 루트 그룹이 없는 버전은 "조건 없음"이 아니라 "조건 미등록"이므로 `NEEDS_REVIEW`로 판정한다(서비스 코드).

### `eligibility_assessments` / `assessment_condition_results`

평가 이력은 사용한 정책 버전과 프로필 revision을 고정해 보존한다.

- 평가: `id`, `user_id`, `policy_version_id`, `profile_revision`, `result_status`, `evaluated_at`; 제약 `(user_id, policy_version_id, profile_revision)` unique
- 같은 조합을 다시 평가하면 새 행을 만들지 않고 기존 행의 결과와 `evaluated_at`을 갱신하며 조건별 결과를 교체한다. 이력은 평가 실행마다가 아니라 프로필 revision 단위로 보존한다.
- 조건 결과: `assessment_id`(판정 삭제 시 CASCADE), `eligibility_condition_id`, `result` (`SATISFIED`, `FAILED`, `UNKNOWN`, `MANUAL_REVIEW`), `reason_code`; `(assessment_id, eligibility_condition_id)` unique
- 설명 문장은 저장하지 않고 `reason_code`(예: `AGE_ABOVE_MAX`, `PROFILE_INCOME_MISSING`, `REFERENCE_DATE_UNSPECIFIED`)만 저장한다. 화면 설명은 앱이 코드와 조건 원문으로 만든다. `reason_code`는 `CHECK` 없이 자바 enum으로 관리한다.
- 결과 설명에 실제 생년월일·소득 금액 등 민감한 입력값을 복사하지 않는다.
- 집계 규칙: OR 대안 중 하나가 모두 충족되면 `ELIGIBLE`; 모든 대안이 확실히 실패하면 `INELIGIBLE`; 미확인·수동 검토가 결과를 바꿀 수 있으면 `NEEDS_REVIEW`.

### `saved_policies`

`user_id`, `policy_id`, `created_at`을 보유한다. 제약 `(user_id, policy_id)` unique. 저장은 특정 버전이 아닌 안정적인 정책 ID에 연결한다.

### `policy_checklist_items`

정책 버전에 명시된 공식 서류·절차 템플릿이다. `id`, `policy_version_id` FK, `item_type`(`DOCUMENT` 서류, `PROCEDURE` 절차; 문자열 + `CHECK`), `title`, `description`, `is_required`(해당자만 내는 서류는 false), `sort_order`를 둔다. 사용자 개인 항목은 MVP에서 제외한다.

### `policy_applications` / `application_status_history`

신청 시도마다 한 행을 만든다. 시작 당시의 `policy_version_id`를 보존하며, 정책 ID는 중복 저장하지 않고 버전을 거쳐 조회한다. 사용자·정책 조합에 unique 제약을 두지 않아 재신청을 지원한다.

- 신청: `id`, `user_id` FK, `policy_version_id` FK, `status`(기본 `PREPARING`), `submitted_at`, `created_at`, `updated_at`
- `submitted_at`은 사용자가 입력한 실제 제출 시각이다. `CHECK`: `PREPARING`이면 NULL, `SUBMITTED`·`APPROVED`·`REJECTED`이면 필수, `WITHDRAWN`은 둘 다 허용. 정정으로 `PREPARING`에 돌아가면 앱이 비운다.
- 신청 생성 시에도 이력 행을 남긴다(`previous_status` NULL → `PREPARING`). 같은 상태로 바꾸는 이력은 `CHECK`로 막는다.
- 상태 이력: `previous_status`, `new_status`, `changed_at` (상태를 바꾸는 주체는 사용자뿐이라 변경 주체 컬럼은 두지 않는다)
- 상태(확정): `PREPARING`(준비 중), `SUBMITTED`(제출함), `APPROVED`(선정), `REJECTED`(탈락), `WITHDRAWN`(제출 전후 불문 사용자가 중단·철회). 사용자가 수동으로 기록하며 청년핏이 제출을 확인한 값이 아니다.
- 허용 전이: `PREPARING`→`SUBMITTED`/`WITHDRAWN`; `SUBMITTED`→`APPROVED`/`REJECTED`/`WITHDRAWN`/`PREPARING`(정정); `APPROVED`·`REJECTED`→`SUBMITTED`/`PREPARING`(정정만, 같은 정책에 진행 중인 신청이 있으면 거절); `WITHDRAWN`은 종료(재시도는 새 신청 기록). 정정을 포함한 모든 전이를 상태 이력에 기록한다.
- 전이 검사는 서비스 코드의 허용 전이 표와 단위 테스트로 보장한다. DB는 상태값만 `CHECK`로 제한하고 트리거는 쓰지 않는다.

### 체크리스트 항목 생성 (2026-11-20)

수집 시 버전과 함께 `policy_checklist_items`를 만든다: 절차 항목 2개(자격·신청 방법 확인, 공식 신청처에서 신청) + 제출 서류. 서류 원문은 한 층짜리 연번 목록일 때만 줄별 `DOCUMENT` 항목으로 나누고, 그 외에는 원문 전체를 담은 항목 하나로 둔다. 서류 원문은 변경 감지 해시에 포함한다.

2026-11-23: 서류는 AI 분리 결과(`document_extractions`)가 `ACCEPTED`이면 그 항목을 쓰고, 없거나 `FALLBACK`이면 위 규칙을 쓴다. AI 항목은 `is_required`를 채운다(`OPTIONAL`만 false, 모름은 true). 해시 키는 필수 항목이면 기존 형식과 같게 유지해 기존 정책이 새 버전이 되지 않게 했다.

### `user_condition_answers` (V14, 2026-12-08)

확인 필요로 남은 원문 조건(`OTHER`)에 사용자가 "해당 / 해당 안 됨 / 모르겠음"으로 답한 기록이다. 조건 ID가 아니라 원문 SHA-256이 키라서, 같은 원문이면 정책 버전이 바뀌어도, 다른 정책에 같은 원문이 있어도 답이 그대로 적용된다.

- `id`, `user_id` FK(`users`, `ON DELETE CASCADE`), `text_hash`(조건 원문 SHA-256, 서버가 계산), `answer`(`APPLIES`, `NOT_APPLIES`, `UNSURE`; 문자열 + `CHECK`), `answered_at`, `updated_at`; 제약 `(user_id, text_hash)` unique
- 원문은 저장하지 않는다. 장애·수급·임신 같은 민감 주제가 든 원문의 답은 저장하지 않고 요청 본문으로만 받아 계산에 쓰고 버린다(키워드 기준이라 일부는 걸러지지 않을 수 있다).
- 답은 저장된 판정(`eligibility_assessments`)과 판정 목록에 섞지 않는다. 정책 상세 응답을 만들 때만 덧씌워, 답한 "해당"을 충족으로 놓고 다시 계산해 충족이면 "본인 확인 완료", "해당 안 됨"이 하나라도 있으면 "해당하지 않는다고 답한 조건 있음"으로 표시한다. 결과는 확인 필요 그대로이고 미충족으로 바꾸지 않는다(원문에 우대 조건·기업 대상 문장이 섞여 있어서).

### `policy_embeddings` (V15, 2026-12-09)

AI 검색(의미 검색)용 정책 벡터다. 정책당 한 행이고, 정책 공개 정보(제목·기관·설명·지원 내용·자격 조건 원문 발췌)를 이어 붙인 글을 OpenAI `text-embedding-3-small`(1536차원)로 만든다. 사용자 데이터는 들어가지 않는다.

- `policy_id` PK·FK(`policies`, `ON DELETE CASCADE`), `text_hash` CHAR(64)(글 형식 버전 + 모델 + 글의 SHA-256), `model` VARCHAR(50), `embedding`(`vector(1536)`), `created_at`, `updated_at`
- 동기화 뒤 해시가 없거나 바뀐 정책만 다시 만든다(실행당 상한, 100개씩 묶어 호출). 첫 결과를 고정하므로 같은 글이면 다시 호출하지 않는다. 판정·정책 버전 해시와 무관하다.
- 보관된 정책의 행은 지우지 않는다. 검색이 보관 정책을 거르고, 다시 공개되면 글이 같을 때 그대로 쓴다.
- 벡터 컬럼은 엔티티에 매핑하지 않고 네이티브 SQL로 쓰고, 검색은 MyBatis의 `<=>` 거리순(기존 목록 필터 재사용)으로 한다. 벡터 인덱스는 만들지 않는다([ADR-0008](adr/0008-semantic-search-pgvector.md)). V15에서 `vector` 확장을 만든다.

### `document_extractions` (V4, 2026-11-23)

제출 서류 원문별 AI 분리 결과 캐시다. 정책이 아니라 원문 텍스트가 키라서 같은 원문은 한 번만 호출하고, LLM 출력이 매번 달라도 정책 버전이 매일 바뀌지 않는다. 다른 출처에서도 재사용한다.

- `id`, `text_hash`(서류 원문 SHA-256, unique), `status`(`ACCEPTED`, `FALLBACK`; 문자열 + `CHECK`), `items`(JSONB `[{title, description, required}]`, `FALLBACK`이면 빈 배열), `model`, `created_at`
- `FALLBACK`: 서류 하나라도 원문 근거(excerpt)가 없거나 아무것도 못 찾음 → 규칙 추출기 사용. 이 결정도 캐시해 다시 호출하지 않는다. 일시적인 API 오류는 저장하지 않고 다음 수집에서 다시 시도한다.
- 공용 데이터라 FK·사용자 삭제와 무관하다. 캐시는 AI 설정(`youthmate.structuring.enabled`)이 꺼져 있어도 읽는다.

### `condition_question_texts` (V16, 2026-12-11)

원문 조건 질문 문장의 AI 다듬기 결과 캐시다. 확인 필요 판정에서 사용자에게 묻는 원문 조건(`eligibility_conditions.source_excerpt`, OTHER)이 법조항 인용·번호 목록으로 길어 읽기 어려워서, 쉬운 말로 정리한 표시 문장을 같은 원문당 한 번만 만든다. 답 저장·판정은 원문 해시 기준 그대로이고 이 표는 표시에만 쓴다.

- `id`, `text_hash`(원문 SHA-256 64자, unique; `user_condition_answers.text_hash`와 같은 값), `display_text`(TEXT, `FALLBACK`이면 빈 문자열), `status`(`ACCEPTED`, `FALLBACK`; 문자열 + `CHECK`), `model`, `prompt_version`(프롬프트를 바꾸면 올리는 문자열, 현재 `v1`), `created_at`
- 원문은 저장하지 않는다(`source_excerpt`에 이미 있다). 사용자 정보는 모델에 보내지 않는다.
- AI 대상: 일반 조건(`CONDITION`)이고 규칙 정리 뒤 100자 이상인 원문만. 제외 대상·민감·질문 불가·짧은 원문은 부르지 않는다. 정책 동기화 뒤 캐시에 없는 해시만 부르고 한 번에 `youthmate.question-text.max-calls-per-run`(기본 300)건까지 순차로 부른다(동기화 락 TTL 60분 안에 끝나도록 한 상한이라 나머지는 다음 실행에서 채운다). 저장 중 `text_hash` 중복이 나면 그 원문만 건너뛴다.
- `FALLBACK`: 모델이 결과를 못 냄(빈 출력)·1,000자 초과. 이 결정도 캐시해 다시 부르지 않는다. 일시적인 API 오류는 저장하지 않고 다음 동기화에서 다시 시도한다.
- 숫자·부정어·길이 규칙을 어긴 결과도 `ACCEPTED`로 저장하고 로그에 해시 앞 8자와 사유 종류만 남긴다(시범에서 규칙에 걸린 13건 모두 사람이 의미 동일로 판정).
- 질문 응답의 `displayText`는 `ACCEPTED` 캐시가 있으면 그 문장, 없으면 규칙 정리(`ConditionQuestions.tidy`: 줄머리 기호·공백 정리와 `지원대상:`·`추가 자격:`·`선정기준:` 세 라벨 제거) 결과이고 `sourceText`는 원문 그대로다. 캐시는 AI 설정이 꺼져 있어도 읽는다.
- 공용 데이터라 FK·사용자 삭제와 무관하다.

### `application_checklist_progress`

신청과 해당 정책 버전 체크리스트 항목의 조합별 완료 기록이다(`application_id`, `checklist_item_id`, `completed_at`; 조합 unique). 완료한 항목만 행이 있고, 체크를 해제하면 행을 지운다(해제 이력은 남기지 않음). 항목이 신청의 정책 버전에 속하는지는 서비스 코드에서 검증한다. 정책 공고 버전이 바뀌어도 기존 신청의 체크리스트는 당시 버전에 남는다.

### `application_drafts` (V8, 2026-11-24)

신청서 작성 초안이다. 한 행이 신청 하나의 문항 하나다. 수집 데이터에 실제 신청서 문항이 없어 공통 자유서술 문항 3개와 사용자가 붙여넣은 공고 문항을 둔다.

- `id`, `application_id` FK(`policy_applications`, `ON DELETE CASCADE`), `question_type`(`MOTIVATION` 신청 사유·지원 동기, `INTRODUCTION` 자기소개·현재 상황, `PLAN` 지원금 활용 계획, `CUSTOM` 붙여넣은 문항; 문자열 + `CHECK`), `question`, `char_limit`(CUSTOM의 글자 수 제한, 양수 또는 NULL), `ai_draft`(마지막 AI 초안), `answer`(사용자가 고친 글, 기본 빈 문자열), `sort_order`, `model`, `generated_at`, `created_at`, `updated_at`
- 공통 문항은 신청당 하나씩: 부분 unique 색인 `(application_id, question_type) WHERE question_type <> 'CUSTOM'`. 신청별 조회 색인 `(application_id, sort_order)`.
- 붙여넣은 문항 수(신청당 10개)·문항 길이(1,000자)는 서비스 코드에서 검사한다. 생성·수정은 신청이 `PREPARING`·`SUBMITTED`일 때만 허용한다.
- OpenAI에 보낸 입력(만 나이·지역·취업 상태·학력·혼인·소득 구간·메모)은 저장하지 않고 결과와 모델 이름만 남긴다.
- 선택 메모는 `policy_applications.draft_note`(VARCHAR(500), NULL)에 신청별로 둔다.

## 4. 삭제·무결성·조회 원칙

- 계정 삭제는 모든 사용자 소유 데이터와 인증 연결을 삭제한다. 정책·출처·버전 같은 공용 데이터는 유지한다.
- 사용자 삭제는 사용자 프로필·인증 수단·이메일 토큰·동의 이력·관심 저장·평가와 조건별 결과·신청·상태 이력·체크리스트 진행·신청서 초안을 함께 삭제한다. cascade 경로를 migration에 명시하고, 공용 정책·출처·버전은 사용자 삭제에 따라 지워지지 않게 한다.
- 정책 버전과 규칙/체크리스트 템플릿은 생성 후 불변으로 취급한다. 이미 참조되는 정책은 물리 삭제보다 `archived_at` 같은 상태로 보존한다.
- `(user_id, policy_id)` 관심 저장, `(policy_id, version_no)`, `(provider, provider_subject)` 및 외부 출처 ID에 unique 제약을 둔다.
- 평가 조회는 `(user_id, evaluated_at)` 및 `(user_id, policy_version_id)`를, 신청 목록은 `(user_id, created_at)`을 우선 색인 후보로 둔다. 실제 쿼리와 데이터량을 확인해 확정한다.
- 타입 규약: 시각은 `TIMESTAMPTZ`, 날짜는 `DATE`, 금액은 `BIGINT`(원 단위). `created_at`은 DB 기본값 `now()`, `updated_at`은 애플리케이션(JPA)이 관리하며 DB 트리거는 쓰지 않는다. 규칙 트리의 순환 방지, 조건과 판정의 버전 일치처럼 DB 제약으로 걸면 버전 ID를 중복 저장해야 하는 검사는 서비스 코드와 테스트로 보장한다(버전과 규칙은 생성 후 불변).
- JPA가 일반 생성·수정·삭제를 소유한다. MyBatis는 정책 탐색·복잡한 JOIN·집계의 조회 전용이며, 같은 테이블을 두 기술이 함께 수정하지 않는다.
- Flyway migration SQL이 스키마 변경의 유일한 기준이다. Hibernate는 `validate`로 불일치를 확인한다. 이미 공유·적용한 migration은 수정하지 않고 후속 migration을 추가한다.

## 5. 아직 정하지 않은 항목

없다. 개인정보 암호화 범위와 백업·로그 보관 기간은 확정해 처리방침에 안내했다.

## 6. 구현 순서 제안

1. 이 ERD의 테이블/관계와 아직 미정인 항목을 검토한다.
2. 승인 후 `V1__create_core_schema.sql`로 첫 Flyway migration을 작성한다(2026-11-15 범위 확정).
   - V1은 이 문서의 핵심 테이블 21개를 포함한다. RAG·임베딩 테이블(pgvector 확장 포함), AI 대화 이력, 알림은 제외하고 각 기능 구현 시 별도 migration으로 추가한다.
   - 지역 초기 데이터는 `V2`로 적재하고, 정책 샘플 데이터는 개발용 시드로 분리한다.
   - 로컬 DB에만 적용된 동안은 V1을 수정하고 DB를 다시 만들 수 있다. 원격 push나 다른 환경 적용 후에는 후속 migration으로만 변경한다.
   - Flyway 의존성과 `ddl-auto=validate` 설정은 migration 작성 시 Spring Boot 4.1 공식 문서를 확인하고 추가한다.
3. JPA 엔티티와 쓰기 흐름을 구현하고 Hibernate `validate`로 일치 여부를 확인한다.
4. 필요한 복잡 조회만 MyBatis mapper로 추가한다.
5. 정책 버전과 조건 평가의 테스트 케이스는 구현 단계에서 별도 요청/검토 후 작성한다.
