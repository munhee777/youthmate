import type { AssessmentStatus, ConditionResult, ReasonCode } from '@/api/types'

export const RESULT_META: Record<AssessmentStatus, { label: string; tone: string; dot: string }> = {
  ELIGIBLE: { label: '받을 수 있어요', tone: 'bg-jade/12 text-jade', dot: 'bg-jade' },
  NEEDS_REVIEW: { label: '확인이 필요해요', tone: 'bg-pass/35 text-ink', dot: 'bg-[#f2b400]' },
  INELIGIBLE: { label: '조건이 안 맞아요', tone: 'bg-muted text-muted-foreground', dot: 'bg-muted-foreground/60' },
}

// 등록된 자격 조건이 없는 정책. 자격이 본문에만 적힌 경우가 있어 누구나 된다고 단정하지 않는다. "받을 수 있어요"와 구분한다
export const OPEN_TO_ALL_META = { label: '등록된 조건이 없어요', tone: 'bg-sky text-ink', dot: 'bg-ink/40' }

export const RESULT_ORDER: AssessmentStatus[] = ['ELIGIBLE', 'NEEDS_REVIEW', 'INELIGIBLE']

export const CONDITION_META: Record<ConditionResult, { mark: string; label: string; tone: string }> = {
  SATISFIED: { mark: '✓', label: '충족', tone: 'bg-jade text-white' },
  FAILED: { mark: '✕', label: '미충족', tone: 'bg-destructive text-white' },
  UNKNOWN: { mark: '?', label: '정보 부족', tone: 'bg-[#f2b400] text-ink' },
  MANUAL_REVIEW: { mark: '!', label: '원문 확인', tone: 'bg-sky text-ink' },
}

export const REASON_LABEL: Record<ReasonCode, string> = {
  MATCHED: '조건에 맞아요',
  BELOW_MIN: '기준보다 낮아요',
  ABOVE_MAX: '기준보다 높아요',
  NOT_EQUAL: '기준과 달라요',
  NOT_ALLOWED_VALUE: '대상에 포함되지 않아요',
  PROFILE_VALUE_MISSING: '내 정보에 이 항목이 없어요',
  PROFILE_INCOME_OUTDATED: '입력한 소득의 기준 연도가 오래됐어요',
  REFERENCE_DATE_UNSPECIFIED: '공고에 나이 기준일이 없어요',
  REFERENCE_DATE_MISSING: '나이 기준일 정보가 없어요',
  AGE_NEAR_BOUNDARY: '나이 기준 경계에 있어 공고 확인이 필요해요',
  SOURCE_CONFLICT: '출처마다 나이 조건이 달라 공식 공고 확인이 필요해요',
  MANUAL_REVIEW_REQUIRED: '공고 원문을 직접 확인해야 해요',
  REGION_NOT_TARGETED: '내 지역이 대상에 없어요',
  REGION_EXCLUDED: '내 지역은 제외 대상이에요',
  REGION_SCOPE_UNSPECIFIED: '대상 지역이 분명하지 않아요. 지역 제한이 있는지 공식 공고에서 확인하세요.',
  RULES_NOT_REGISTERED: '자격 조건이 아직 정리되지 않았어요',
}

// 이 이유로 확인이 필요하면 내 정보를 채워서 풀 수 있다
export const FIXABLE_BY_PROFILE: ReasonCode[] = ['PROFILE_VALUE_MISSING', 'PROFILE_INCOME_OUTDATED']
