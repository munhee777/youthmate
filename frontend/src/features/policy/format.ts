import type {
  ApplicationPeriodType,
  ApplicationStatus,
  EligibilityAttribute,
  PolicyCategory,
  RegionScope,
  SourceCode,
} from '@/api/types'

export const APPLICATION_STATUS_LABEL: Record<ApplicationStatus, string> = {
  OPEN: '모집 중',
  UPCOMING: '모집 예정',
  TO_BE_ANNOUNCED: '기간 미정',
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
  GENDER: '성별',
  SPECIAL_TARGET: '특화 대상',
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
  FREELANCER: '프리랜서',
  DAILY_WORKER: '일용근로자',
  SHORT_TERM_WORKER: '단기근로자',
  FOUNDER: '(예비)창업자',
  FARMER: '영농종사자',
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
  MALE: '남성',
  FEMALE: '여성',
  SME_EMPLOYEE: '중소기업 재직',
  SOLDIER: '군 복무 중',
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

function alwaysOpenText(businessEnd: string | null): string {
  return businessEnd && plausibleDate(businessEnd) ? `상시 모집 (사업 종료일 ${businessEnd})` : '상시 모집'
}

export function periodText(
  type: ApplicationPeriodType | null,
  start: string | null,
  end: string | null,
  businessEnd: string | null,
): string {
  if (type === 'ALWAYS_OPEN') return alwaysOpenText(businessEnd)
  if (type === 'TO_BE_ANNOUNCED' || type == null) return '모집 기간 미정'
  if (type === 'CLOSED' && !start && !end) return '모집 마감'
  if (!plausibleDate(start) || !plausibleDate(end)) return '모집 기간 미정'
  return `${start ?? ''} ~ ${end ?? ''}`
}

// 0001-01-01 같은 수집 오류 날짜는 보여 주지 않는다
export function plausibleDate(d: string | null): boolean {
  if (!d) return true
  const year = Number(d.slice(0, 4))
  return year >= 1990 && year <= 2100
}

// 목록 카드용. 요약에는 기간 유형이 없어 상태와 날짜로 상시 모집·기간 미정을 구분한다
export function summaryPeriodText(
  status: ApplicationStatus,
  start: string | null,
  end: string | null,
  businessEnd: string | null,
): string | null {
  if (status === 'TO_BE_ANNOUNCED') return '모집 기간 미정'
  if (!start && !end) return status === 'OPEN' ? alwaysOpenText(businessEnd) : null
  if (!plausibleDate(start) || !plausibleDate(end)) return '모집 기간 미정'
  return `${start ?? ''} ~ ${end ?? ''}`
}

// 모집 중인 정책의 마감까지 남은 날. 날짜 문자열(YYYY-MM-DD)을 한국 날짜 기준으로 비교한다
export function daysUntilEnd(status: ApplicationStatus, end: string | null): number | null {
  if (status !== 'OPEN' || !end) return null
  const today = new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })
  const days = Math.round((Date.parse(end) - Date.parse(today)) / 86_400_000)
  return days < 0 ? null : days
}

export function daysLeftText(status: ApplicationStatus, end: string | null): string | null {
  const days = daysUntilEnd(status, end)
  if (days === null) return null
  return days === 0 ? '오늘 마감' : `마감 D-${days}`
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

export interface CategoryMeta {
  label: string
  icon: string
  // 타일 배경. 글자는 모두 잉크 남색이라 밝은 색만 쓴다
  tint: string
}

export const CATEGORY: Record<PolicyCategory, CategoryMeta> = {
  JOB: { label: '일자리', icon: '/icons/3d/briefcase.png', tint: '#ffe17a' },
  HOUSING: { label: '주거', icon: '/icons/3d/house_with_garden.png', tint: '#a8e8cf' },
  EDUCATION: { label: '교육', icon: '/icons/3d/graduation_cap.png', tint: '#c9d8ff' },
  WELFARE_CULTURE: { label: '복지·문화', icon: '/icons/3d/wrapped_gift.png', tint: '#ffc9d6' },
  PARTICIPATION: { label: '참여·권리', icon: '/icons/3d/megaphone.png', tint: '#ddd0ff' },
}

export const CATEGORY_ORDER: PolicyCategory[] = ['JOB', 'HOUSING', 'EDUCATION', 'WELFARE_CULTURE', 'PARTICIPATION']
