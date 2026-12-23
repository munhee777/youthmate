# 성능 측정 기록

측정마다 폴더 하나를 둔다. 성능 측정 폴더에는 아래를 함께 둔다. 품질 평가 폴더는 설명 문서와 원자료 JSON을 둔다(AI 검색 전후 비교에는 원문과 이미지도 있다).
- 설명 문서 `README.md`: 문제 → 원인 → 해결 → 결과 → 배운 것, 환경
- 측정 원문 `measurements.txt`
- 이미지 `chart.png`, `measurements.png`

| 날짜 | 주제 | 결과 |
|---|---|---|
| 2026-11-24 (재측정 11-30) | [판정 목록 최적화 1단계: 대상 지역을 신청자 지역으로 거르기](2026-11-24-eligibility-list-region-filter/README.md) | 당시 0.55초 → 0.28초(정책 약 4,000건). 재측정: `findTargets` 230ms → 15ms |
| 2026-11-30 | [판정 목록 최적화 2단계: MyBatis resultMap 명시](2026-11-30-eligibility-list-resultmap/README.md) | 0.40초 → 0.19초 (정책 5,414건) |
| 2026-12-03 | [판정 목록 재측정: 충돌 플래그의 비용](2026-12-03-eligibility-list-recheck/README.md) | 전체 143ms로 동일, 플래그 비용 약 5ms (정책 5,676건, 같은 조건 A/B) |
| 2026-12-03 | [판정 목록 3단계: VersionRow resultMap 명시](2026-12-03-eligibility-list-versionrow/README.md) | 현재 버전 조회 84ms → 23ms, 목록 전체 251ms → 186ms (정책 5,677건, 같은 조건 A/B) |
| 2026-12-07 | [판정 목록 마감일 순 정렬: 성능 영향 확인](2026-12-07-eligibility-list-enddate-sort/README.md) | 목록 전체 188ms → 191ms로 오차 범위, 판정 결과 동일 (정책 5,677건, 같은 조건 A/B) |
| 2026-12-09 | [의미 검색(AI 검색) 평가: 키워드 검색과 비교](2026-12-09-semantic-search/README.md) | 상위 5개 정답률 AI 0.92 대 키워드 0.28(문장·조건형 8개는 키워드 0건), 단어형은 비슷. DB 거리 계산 중앙값 62ms (정책 5,678건, 인덱스 없음) |
| 2026-12-11 | [원문 조건 질문 AI 다듬기 시범](2026-12-11-question-rewrite/README.md) | 표본 30건을 luna·terra로 다듬어 사람이 판정: 의미 변경 0/59, 가독성은 200자 이상 원문에서 luna 9/10 개선, 짧은 원문·제외 대상 문장은 개선 없음. 비용 luna $0.004 대 terra $0.033. 관계 보존 규칙을 더한 프롬프트 v2는 무작위 19건에서 5건만 선택돼 v1 유지 |
| 2026-12-12 | [AI 검색 마감 정책 기본 숨김 전후](2026-12-11-search-baseline/README.md) | 질의 40개·사람 판정 356건: 상위 5 중 지금 신청 가능한 정답률 0.21 → 0.45, 마감 비율 58% → 0%, 관련성(P@5)은 0.68 → 0.65. 오타·줄임말과 부정·영어 질의는 여전히 약함 |
| 2026-12-12 | [AI 검색 2차 보완: 이름 일치·지역·줄임말](2026-12-11-search-baseline/README.md) | 같은 질의 40개: P@5 0.65 → 0.66, 지역·나이 질의 0.70 → 0.75. 마감 제외 기준 키워드 검색 P@5는 0.21(`raw.json` 키워드 결과에서 마감을 뺀 값) |
| 2026-12-20 | [정책 검색: 띄어 쓴 단어로 찾기](2026-12-20-keyword-search-words/README.md) | "서울 월세" 0건 → 8건, "경남 창업" 0건 → 29건. 지역 조건을 EXISTS에서 IN 집합으로 바꿔 두 단어 검색 252~471ms → 125~163ms (정책 5,667건) |
| 2026-12-23 | [AI 검색이 몰리면 사이트 전체가 멈추던 문제](2026-12-23-ai-search-connection-pool/README.md) | 동시 AI 검색 10건: 일반 목록 30초 뒤 500 → 0.9초 (DB 연결 풀 10개, 같은 조건 A/B) |
| 2026-12-23 | [정책 목록에 사업 종료일 추가: 성능 영향 확인](2026-12-23-list-business-end-date/README.md) | 목록 쿼리 1페이지 14.1ms → 14.3ms로 같음, 61페이지는 15.2ms → 27.8ms (정책 5,667건, 같은 조건 A/B) |

## 이미지 다시 그리기
`chart.json`이 있는 폴더는 그 파일(차트 정의)과 `measurements.txt`를 읽어 PNG를 만든다. macOS의 Chrome만 쓰고 새 의존성은 없다.

```bash
python3 docs/portfolio/performance/tools/render.py docs/portfolio/performance/<측정 폴더>
```
