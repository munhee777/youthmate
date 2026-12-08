import type { ReactNode } from 'react'
import { BriefcaseIcon, CircleHelpIcon, EllipsisIcon, GraduationCapIcon, SearchIcon, StoreIcon } from 'lucide-react'
import type { EducationLevel, EmploymentExtra, EmploymentStatus, Gender, Marriage, ProfileInputStatus, SpecialTarget } from '@/api/types'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'

export const EMPLOYMENT_OPTIONS: { value: EmploymentStatus; label: string; icon: ReactNode }[] = [
  { value: 'EMPLOYED', label: '재직 중', icon: <BriefcaseIcon className="size-6" /> },
  { value: 'JOB_SEEKING', label: '구직 중', icon: <SearchIcon className="size-6" /> },
  { value: 'STUDENT', label: '학생', icon: <GraduationCapIcon className="size-6" /> },
  { value: 'SELF_EMPLOYED', label: '자영업', icon: <StoreIcon className="size-6" /> },
  { value: 'OTHER', label: '기타', icon: <EllipsisIcon className="size-6" /> },
  { value: 'UNKNOWN', label: '잘 모르겠어요', icon: <CircleHelpIcon className="size-6" /> },
]

export const EDUCATION_OPTIONS: { value: EducationLevel; label: string }[] = [
  { value: 'BELOW_HIGH_SCHOOL', label: '고졸 미만' },
  { value: 'HIGH_SCHOOL_ENROLLED', label: '고교 재학' },
  { value: 'HIGH_SCHOOL_GRADUATING', label: '고교 졸업 예정' },
  { value: 'HIGH_SCHOOL_GRADUATE', label: '고교 졸업' },
  { value: 'UNIVERSITY_ENROLLED', label: '대학 재학' },
  { value: 'UNIVERSITY_GRADUATING', label: '대학 졸업 예정' },
  { value: 'UNIVERSITY_GRADUATE', label: '대학 졸업' },
  { value: 'GRADUATE_SCHOOL', label: '대학원' },
  { value: 'OTHER', label: '기타' },
]

export const MARRIAGE_OPTIONS: { value: Marriage; label: string }[] = [
  { value: 'SINGLE', label: '미혼' },
  { value: 'MARRIED', label: '기혼' },
  { value: 'OTHER', label: '기타(이혼·사별 등)' },
]

export const GENDER_OPTIONS: { value: Gender; label: string }[] = [
  { value: 'MALE', label: '남성' },
  { value: 'FEMALE', label: '여성' },
]

export const EMPLOYMENT_EXTRA_OPTIONS: { value: EmploymentExtra; label: string }[] = [
  { value: 'FREELANCER', label: '프리랜서' },
  { value: 'DAILY_WORKER', label: '일용근로자' },
  { value: 'SHORT_TERM_WORKER', label: '단기근로자' },
  { value: 'FOUNDER', label: '(예비)창업자' },
  { value: 'FARMER', label: '영농종사자' },
]

export const SPECIAL_TARGET_OPTIONS: { value: SpecialTarget; label: string }[] = [
  { value: 'SME_EMPLOYEE', label: '중소기업 재직' },
  { value: 'SOLDIER', label: '군 복무 중' },
]

// 선택지 외에 "모름"과 "답하지 않음"도 고를 수 있다. 아무것도 고르지 않으면 미응답
const UNKNOWN = '__UNKNOWN'
const DECLINED = '__DECLINED'

export interface Choice<T extends string> {
  status: ProfileInputStatus
  value: T | null
}

export function toChoiceValue<T extends string>(choice: Choice<T>): string {
  if (choice.status === 'PROVIDED' && choice.value) return choice.value
  if (choice.status === 'UNKNOWN') return UNKNOWN
  if (choice.status === 'DECLINED') return DECLINED
  return ''
}

export function fromChoiceValue<T extends string>(v: string): Choice<T> {
  if (v === '') return { status: 'NOT_ANSWERED', value: null }
  if (v === UNKNOWN) return { status: 'UNKNOWN', value: null }
  if (v === DECLINED) return { status: 'DECLINED', value: null }
  return { status: 'PROVIDED', value: v as T }
}

export function OptionalChoice<T extends string>({
  label,
  options,
  choice,
  onChange,
  allowUnknown = true,
}: {
  label: string
  options: { value: T; label: string }[]
  choice: Choice<T>
  onChange: (next: Choice<T>) => void
  // 성별처럼 "모름"이 어색한 질문은 끈다
  allowUnknown?: boolean
}) {
  return (
    <fieldset className="space-y-3">
      <legend className="text-[0.95rem] font-extrabold">{label}</legend>
      <ToggleGroup
        type="single"
        variant="outline"
        value={toChoiceValue(choice)}
        onValueChange={(v) => onChange(fromChoiceValue<T>(v))}
        className="flex-wrap justify-start gap-2"
        aria-label={label}
      >
        {options.map((o) => (
          <ToggleGroupItem key={o.value} value={o.value} className="h-10 px-4">
            {o.label}
          </ToggleGroupItem>
        ))}
        {allowUnknown && (
          <ToggleGroupItem value={UNKNOWN} className="h-10 px-4 text-muted-foreground">
            모름
          </ToggleGroupItem>
        )}
        <ToggleGroupItem value={DECLINED} className="h-10 px-4 text-muted-foreground">
          답하지 않을래요
        </ToggleGroupItem>
      </ToggleGroup>
    </fieldset>
  )
}

const NONE = '__NONE'

export interface ExtrasValue<T extends string> {
  status: ProfileInputStatus
  values: T[]
}

// 여러 개 고를 수 있는 항목. 항목을 고르거나, "해당 없음"·"답하지 않을래요" 중 하나를 고른다. 아무것도 안 고르면 미응답
export function ExtrasChoice<T extends string>({
  label,
  ariaLabel,
  options,
  value,
  onChange,
}: {
  label: string
  ariaLabel: string
  options: { value: T; label: string }[]
  value: ExtrasValue<T>
  onChange: (next: ExtrasValue<T>) => void
}) {
  const none = value.status === 'PROVIDED' && value.values.length === 0
  return (
    <fieldset className="space-y-3">
      <legend className="text-[0.95rem] font-extrabold">{label}</legend>
      <p className="text-sm text-muted-foreground">여러 개 고를 수 있어요. 아니라면 "해당 없음"을 눌러 주세요. 답하면 맞는 정책을 더 정확히 가려 드려요.</p>
      <ToggleGroup
        type="multiple"
        variant="outline"
        value={value.status === 'PROVIDED' ? value.values : []}
        onValueChange={(v) => onChange(v.length ? { status: 'PROVIDED', values: v as T[] } : { status: 'NOT_ANSWERED', values: [] })}
        className="flex-wrap justify-start gap-2"
        aria-label={ariaLabel}
      >
        {options.map((o) => (
          <ToggleGroupItem key={o.value} value={o.value} className="h-10 px-4">
            {o.label}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      <ToggleGroup
        type="single"
        variant="outline"
        value={none ? NONE : value.status === 'DECLINED' ? DECLINED : ''}
        onValueChange={(v) =>
          onChange(v === NONE ? { status: 'PROVIDED', values: [] } : v === DECLINED ? { status: 'DECLINED', values: [] } : { status: 'NOT_ANSWERED', values: [] })
        }
        className="flex-wrap justify-start gap-2"
        aria-label={`${ariaLabel} 응답`}
      >
        <ToggleGroupItem value={NONE} className="h-10 px-4">
          해당 없음
        </ToggleGroupItem>
        <ToggleGroupItem value={DECLINED} className="h-10 px-4 text-muted-foreground">
          답하지 않을래요
        </ToggleGroupItem>
      </ToggleGroup>
    </fieldset>
  )
}
