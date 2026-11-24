import type {
  ApplicationPeriodType,
  ApplicationStatus,
  EligibilityAttribute,
  RegionScope,
  SourceCode,
} from '@/api/types'

export const APPLICATION_STATUS_LABEL: Record<ApplicationStatus, string> = {
  OPEN: '모집 중',
  UPCOMING: '모집 예정',
  CLOSED: '마감',
}

export const SOURCE_LABEL: Record<SourceCode, string> = {
  YOUTH_CENTER: '온통청년',
  GOV24: '정부24',
  BOKJIRO: '복지로',
  WORK24: '고용24',
  HOUSING_FUND: '주택도시기금',
  LOCAL_GOVERNMENT: '지자체',
  MANUAL: '직접 등록',
}

export const ATTRIBUTE_LABEL: Record<EligibilityAttribute, string> = {
  AGE: '나이',
  EMPLOYMENT_STATUS: '취업 상태',
  EDUCATION_LEVEL: '학력',
  MARITAL_STATUS: '혼인',
  PERSONAL_ANNUAL_INCOME: '개인 연소득',
  HOUSEHOLD_ANNUAL_INCOME: '가구 연소득',
  HOUSEHOLD_SIZE: '가구원 수',
  OTHER: '기타 조건',
}

const VALUE_LABEL: Record<string, string> = {
  EMPLOYED: '재직',
  JOB_SEEKING: '구직 중',
  STUDENT: '학생',
  SELF_EMPLOYED: '자영업',
  UNKNOWN: '모름',
  BELOW_HIGH_SCHOOL: '고졸 미만',
  HIGH_SCHOOL_ENROLLED: '고교 재학',
  HIGH_SCHOOL_GRADUATING: '고교 졸업 예정',
  HIGH_SCHOOL_GRADUATE: '고교 졸업',
  UNIVERSITY_ENROLLED: '대학 재학',
  UNIVERSITY_GRADUATING: '대학 졸업 예정',
  UNIVERSITY_GRADUATE: '대학 졸업',
  GRADUATE_SCHOOL: '대학원',
  SINGLE: '미혼',
  MARRIED: '기혼',
  OTHER: '기타',
}

export function valueLabel(code: string): string {
  return VALUE_LABEL[code] ?? code
}

export function regionText(scope: RegionScope, names: string[]): string {
  switch (scope) {
    case 'NATIONWIDE':
      return '전국'
    case 'UNSPECIFIED':
      return '지역 확인 필요'
    case 'EXCLUDED_REGIONS':
      return `${names.join(', ')} 제외`
    case 'INCLUDED_REGIONS':
      return names.length > 3 ? `${names.slice(0, 3).join(', ')} 외 ${names.length - 3}곳` : names.join(', ')
  }
}

export function periodText(
  type: ApplicationPeriodType | null,
  start: string | null,
  end: string | null,
): string {
  if (type === 'ALWAYS_OPEN') return '상시 모집'
  if (type === 'TO_BE_ANNOUNCED' || type == null) return '모집 기간 미정'
  if (type === 'CLOSED' && !start && !end) return '모집 마감'
  return `${start ?? ''} ~ ${end ?? ''}`
}

const wonFormat = new Intl.NumberFormat('ko-KR')

export function wonText(won: number): string {
  return won >= 10_000 && won % 10_000 === 0 ? `${wonFormat.format(won / 10_000)}만 원` : `${wonFormat.format(won)}원`
}

// 외부 수집 데이터의 링크라 javascript: 같은 주소가 들어와도 열리지 않게 http(s)만 허용한다
export function safeUrl(url: string | null): string | null {
  if (!url) return null
  try {
    const parsed = new URL(url)
    return parsed.protocol === 'http:' || parsed.protocol === 'https:' ? parsed.href : null
  } catch {
    return null
  }
}
