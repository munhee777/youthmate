import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '@/api/client'
import { saveProfile, useProfile } from '@/api/profile'
import { useSidoList, useSigunguList } from '@/api/regions'
import type { EducationLevel, EmploymentExtrasAnswer, EmploymentStatus, Gender, IncomeAnswer, Marriage, Profile, ProfileInputStatus, SpecialTargetsAnswer } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { FormAlert } from '@/features/auth/FormBits'
import {
  EDUCATION_OPTIONS,
  EMPLOYMENT_EXTRA_OPTIONS,
  EMPLOYMENT_OPTIONS,
  ExtrasChoice,
  GENDER_OPTIONS,
  MARRIAGE_OPTIONS,
  OptionalChoice,
  SPECIAL_TARGET_OPTIONS,
  type Choice,
} from '@/features/onboarding/questions'
import { usePageTitle } from '@/lib/usePageTitle'

const MIN_AGE = 14
const STEPS = [
  { title: '생년월일을 알려 주세요', why: '나이 조건이 있는 정책을 가려내는 데 써요.' },
  { title: '어디에 살고 있나요?', why: '지역마다 받을 수 있는 정책이 달라서 시·군·구까지 필요해요.' },
  { title: '지금 어떤 일을 하고 있나요?', why: '취업 상태에 따라 대상이 나뉘는 정책이 많아요. 프리랜서·창업 준비·농업처럼 겹치는 것은 아래에서 함께 골라 주세요.' },
  { title: '더 정확하게 판정하려면', why: '모두 선택 항목이에요. 비워 두면 해당 조건은 "확인 필요"로 보여 드려요.' },
]

// 만 나이 기준일: 오늘에서 14년을 뺀 날까지 태어났어야 한다
function latestBirthDate() {
  const d = new Date()
  d.setFullYear(d.getFullYear() - MIN_AGE)
  return d.toLocaleDateString('sv-SE')
}

const LATEST_BIRTH_DATE = latestBirthDate()
const LAST_YEAR = new Date().getFullYear() - 1
// 서버는 작년보다 오래된 소득을 판정에 쓰지 않는다
const INCOME_YEARS = [LAST_YEAR + 1, LAST_YEAR]

const sidoOf = (code: string) => `${code.slice(0, 2)}00000000`
const NOT_ANSWERED_INCOME: IncomeAnswer = { status: 'NOT_ANSWERED', annualGrossIncome: null, referenceYear: null }

interface IncomeDraft {
  status: ProfileInputStatus
  manwon: string
  year: string
}

export function OnboardingPage() {
  usePageTitle('내 정보 입력')
  const profile = useProfile()

  return (
    <div className="mx-auto max-w-2xl">
      {profile.isPending ? (
        <Skeleton className="h-[32rem] rounded-[32px] bg-muted" />
      ) : profile.data === undefined ? (
        <ErrorNotice title="내 정보를 불러오지 못했어요." error={profile.error} onRetry={() => profile.refetch()} />
      ) : (
        <OnboardingForm initial={profile.data} />
      )}
    </div>
  )
}

function OnboardingForm({ initial }: { initial: Profile | null }) {
  const navigate = useNavigate()
  // 처음 입력했으면 바로 판정 결과를 보여 주고, 수정이면 원래 화면으로 돌아간다
  const requestedFrom = (useLocation().state as { from?: string } | null)?.from
  // 로그아웃 상태로 이 화면을 열었다면 from이 이 화면 자신이라, 저장해도 제자리에 머문다
  const from = requestedFrom && requestedFrom !== '/onboarding' ? requestedFrom : initial ? '/' : '/eligibility'
  const queryClient = useQueryClient()

  const [step, setStep] = useState(0)
  const heading = useRef<HTMLHeadingElement>(null)
  const announcedStep = useRef(step)
  // 단계가 바뀐 것을 화면 낭독기가 읽게 제목으로 초점을 옮긴다. 첫 화면은 생년월일 칸의 autoFocus를 그대로 둔다
  useEffect(() => {
    if (announcedStep.current === step) return
    announcedStep.current = step
    heading.current?.focus()
  }, [step])
  const [dateOfBirth, setDateOfBirth] = useState(initial?.dateOfBirth ?? '')
  const [sido, setSido] = useState(initial ? sidoOf(initial.residenceRegion.code) : '')
  const [sigungu, setSigungu] = useState(initial?.residenceRegion.code ?? '')
  const [employment, setEmployment] = useState<EmploymentStatus | ''>(initial?.employmentStatus ?? '')
  const [education, setEducation] = useState<Choice<EducationLevel>>(
    initial ? { status: initial.education.status, value: initial.education.level } : { status: 'NOT_ANSWERED', value: null },
  )
  const [marriage, setMarriage] = useState<Choice<Marriage>>(initial?.marriage ?? { status: 'NOT_ANSWERED', value: null })
  const [employmentExtras, setEmploymentExtras] = useState<EmploymentExtrasAnswer>(
    initial?.employmentExtras ?? { status: 'NOT_ANSWERED', values: [] },
  )
  const [specialTargets, setSpecialTargets] = useState<SpecialTargetsAnswer>(
    initial?.specialTargets ?? { status: 'NOT_ANSWERED', values: [] },
  )
  const [gender, setGender] = useState<Choice<Gender>>(initial?.gender ?? { status: 'NOT_ANSWERED', value: null })
  const [income, setIncome] = useState<IncomeDraft>({
    status: initial?.personalIncome.status ?? 'NOT_ANSWERED',
    manwon: initial?.personalIncome.annualGrossIncome != null ? String(initial.personalIncome.annualGrossIncome / 10_000) : '',
    year: String(initial?.personalIncome.referenceYear ?? LAST_YEAR),
  })

  const sidoList = useSidoList()
  const sigunguList = useSigunguList(sido || undefined)

  const save = useMutation({
    mutationFn: () =>
      saveProfile({
        dateOfBirth,
        residenceRegionCode: sigungu,
        employmentStatus: employment as EmploymentStatus,
        personalIncome:
          income.status === 'PROVIDED'
            ? { status: 'PROVIDED', annualGrossIncome: Math.round(Number(income.manwon) * 10_000), referenceYear: Number(income.year) }
            : { status: income.status, annualGrossIncome: null, referenceYear: null },
        // PUT은 프로필 전체를 바꾸므로, 이 화면에서 묻지 않는 가구 정보는 기존 값을 그대로 보낸다
        householdIncome: initial?.householdIncome ?? NOT_ANSWERED_INCOME,
        householdSize: initial?.householdSize ?? { status: 'NOT_ANSWERED', size: null },
        education: { status: education.status, level: education.value },
        marriage,
        gender,
        employmentExtras,
        specialTargets,
      }),
    onSuccess: (saved) => {
      queryClient.setQueryData(['profile'], saved)
      queryClient.invalidateQueries({ queryKey: ['me'] })
      queryClient.invalidateQueries({ queryKey: ['eligibility'] })
      // AI 검색은 다시 마운트해도 재요청하지 않으므로, 예전 배지가 남지 않게 캐시를 지운다
      queryClient.removeQueries({ queryKey: ['policies-ai'] })
      navigate(from, { replace: true })
    },
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'UNDER_AGE') setStep(0)
      if (error instanceof ApiError && (error.code === 'INVALID_REGION' || error.code === 'REGION_NOT_FOUND')) setStep(1)
    },
  })

  const incomeValid = income.status !== 'PROVIDED' || (income.manwon !== '' && Number(income.manwon) >= 0)
  const valid = [
    dateOfBirth !== '' && dateOfBirth >= '1900-01-01' && dateOfBirth <= LATEST_BIRTH_DATE,
    sigungu !== '',
    employment !== '',
    incomeValid,
  ][step]
  const last = step === STEPS.length - 1
  const hint = [
    dateOfBirth === '' ? '생년월일을 입력해 주세요.' : `만 ${MIN_AGE}세 이상, 1900년 이후 출생만 입력할 수 있어요.`,
    '시·군·구까지 골라 주세요.',
    '취업 상태를 골라 주세요.',
    '연 소득을 만원 단위 숫자로 입력해 주세요.',
  ][step]

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    if (!valid) return
    if (last) save.mutate()
    else setStep(step + 1)
  }

  const chooseSido = (code: string) => {
    setSido(code)
    setSigungu('')
  }

  return (
    <form onSubmit={onSubmit} className="raised overflow-hidden rounded-[32px] bg-card">
      <header className="space-y-3 bg-[linear-gradient(165deg,#3f7dff_0%,#8db8ff_65%,#dbe8ff_100%)] px-6 pt-7 pb-6 sm:px-10">
        <p className="text-sm font-bold text-white/85 tabular-nums">
          {step + 1} / {STEPS.length}
        </p>
        <h1 ref={heading} tabIndex={-1} className="scroll-mt-32 text-[1.75rem] leading-tight font-black tracking-[-0.04em] text-white outline-none">{STEPS[step].title}</h1>
        <p className="text-white/85">{STEPS[step].why}</p>
        <div className="h-2 overflow-hidden rounded-full bg-white/35" role="progressbar" aria-valuemin={1} aria-valuemax={STEPS.length} aria-valuenow={step + 1}>
          <div className="h-full rounded-full bg-white transition-[width] duration-300" style={{ width: `${((step + 1) / STEPS.length) * 100}%` }} />
        </div>
      </header>

      <div className="space-y-6 px-6 py-8 sm:px-10">
        {step === 0 && (
          <Input
            type="date"
            aria-label="생년월일"
            min="1900-01-01"
            max={LATEST_BIRTH_DATE}
            value={dateOfBirth}
            onChange={(e) => setDateOfBirth(e.target.value)}
            className="max-w-xs text-lg"
            autoFocus
          />
        )}

        {step === 1 && (
          <div className="flex flex-wrap gap-3">
            <Select value={sido} onValueChange={chooseSido}>
              <SelectTrigger className="h-11 w-44" aria-label="시·도">
                <SelectValue placeholder="시·도 선택" />
              </SelectTrigger>
              <SelectContent>
                {sidoList.data?.map((r) => (
                  <SelectItem key={r.code} value={r.code}>
                    {r.name}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            <SigunguSelect
              options={sigunguList.data}
              value={sigungu}
              onChange={setSigungu}
              disabled={!sido}
            />
            {sidoList.isError && (
              <div className="basis-full">
                <ErrorNotice title="시·도 목록을 불러오지 못했어요." error={sidoList.error} onRetry={() => sidoList.refetch()} />
              </div>
            )}
            {sigunguList.isError && (
              <div className="basis-full">
                <ErrorNotice title="시·군·구 목록을 불러오지 못했어요." error={sigunguList.error} onRetry={() => sigunguList.refetch()} />
              </div>
            )}
          </div>
        )}

        {step === 2 && (
          <div className="space-y-7">
            <ToggleGroup
              type="single"
              variant="outline"
              value={employment}
              // 고른 것을 다시 누르면 빈 값이 온다. 필수 항목이라 선택을 지우지 않는다
              onValueChange={(v) => v && setEmployment(v as EmploymentStatus)}
              className="grid w-full grid-cols-2 gap-3 sm:grid-cols-3"
              aria-label="취업 상태"
            >
              {EMPLOYMENT_OPTIONS.map((o) => (
                <ToggleGroupItem key={o.value} value={o.value} className="h-24 w-full flex-col gap-2 rounded-2xl! text-[0.95rem]">
                  {o.icon}
                  {o.label}
                </ToggleGroupItem>
              ))}
            </ToggleGroup>
            <ExtrasChoice
              label="추가로 해당하는 것 (선택)"
              ariaLabel="추가로 해당하는 취업 항목"
              options={EMPLOYMENT_EXTRA_OPTIONS}
              value={employmentExtras}
              onChange={setEmploymentExtras}
            />
            <ExtrasChoice
              label="그 밖에 해당하는 것 (선택)"
              ariaLabel="그 밖에 해당하는 항목"
              options={SPECIAL_TARGET_OPTIONS}
              value={specialTargets}
              onChange={setSpecialTargets}
            />
          </div>
        )}

        {step === 3 && (
          <div className="space-y-7">
            <OptionalChoice label="학력" options={EDUCATION_OPTIONS} choice={education} onChange={setEducation} />
            <OptionalChoice label="혼인" options={MARRIAGE_OPTIONS} choice={marriage} onChange={setMarriage} />
            <OptionalChoice label="성별" options={GENDER_OPTIONS} choice={gender} onChange={setGender} allowUnknown={false} />
            <fieldset className="space-y-3">
              <legend className="text-[0.95rem] font-extrabold">개인 연소득 (세전)</legend>
              <ToggleGroup
                type="single"
                variant="outline"
                value={income.status === 'NOT_ANSWERED' ? '' : income.status}
                onValueChange={(v) => setIncome({ ...income, status: (v || 'NOT_ANSWERED') as ProfileInputStatus })}
                className="flex-wrap justify-start gap-2"
                aria-label="개인 연소득"
              >
                <ToggleGroupItem value="PROVIDED" className="h-10 px-4">
                  입력할게요
                </ToggleGroupItem>
                <ToggleGroupItem value="UNKNOWN" className="h-10 px-4 text-muted-foreground">
                  모름
                </ToggleGroupItem>
                <ToggleGroupItem value="DECLINED" className="h-10 px-4 text-muted-foreground">
                  답하지 않을래요
                </ToggleGroupItem>
              </ToggleGroup>
              {income.status === 'PROVIDED' && (
                <div className="flex flex-wrap items-center gap-3">
                  <Select value={income.year} onValueChange={(year) => setIncome({ ...income, year })}>
                    <SelectTrigger className="h-11 min-w-32" aria-label="기준 연도">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {/* 예전에 저장한 연도는 빈 칸이 되지 않게 남긴다 */}
                      {[...new Set([...INCOME_YEARS, Number(income.year)])].map((y) => (
                        <SelectItem key={y} value={String(y)}>
                          {y}년{!INCOME_YEARS.includes(y) && '(오래됨)'}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                  <div className="relative">
                    <Input
                      inputMode="numeric"
                      aria-label="연소득(만 원)"
                      placeholder="3200"
                      value={income.manwon}
                      onChange={(e) => setIncome({ ...income, manwon: e.target.value.replace(/[^0-9]/g, '').slice(0, 7) })}
                      className="w-40 pr-14 text-right tabular-nums"
                    />
                    <span className="pointer-events-none absolute inset-y-0 right-4 grid place-items-center text-sm font-semibold text-muted-foreground">
                      만 원
                    </span>
                  </div>
                </div>
              )}
            </fieldset>
          </div>
        )}

        {save.isError && <FormAlert>{save.error.message}</FormAlert>}

        {!valid && <p className="text-right text-sm text-muted-foreground">{hint}</p>}

        <div className="flex items-center justify-between gap-3 border-t border-dashed border-ink/15 pt-6">
          <Button type="button" variant="outline" disabled={step === 0} onClick={() => setStep(step - 1)}>
            이전
          </Button>
          <Button type="submit" disabled={!valid || save.isPending} className="min-w-32">
            {last ? (save.isPending ? '저장하는 중' : '저장하기') : '다음'}
          </Button>
        </div>
      </div>
    </form>
  )
}

// 시·군·구가 하나뿐인 곳(세종)은 바로 선택해 준다
function SigunguSelect({
  options,
  value,
  onChange,
  disabled,
}: {
  options: { code: string; name: string }[] | undefined
  value: string
  onChange: (code: string) => void
  disabled: boolean
}) {
  const only = options?.length === 1 ? options[0].code : ''
  useEffect(() => {
    if (only && value !== only) onChange(only)
  }, [only, value, onChange])

  return (
    <Select value={value} onValueChange={onChange} disabled={disabled || !options?.length}>
      <SelectTrigger className="h-11 w-44" aria-label="시·군·구">
        <SelectValue placeholder="시·군·구 선택" />
      </SelectTrigger>
      <SelectContent>
        {options?.map((r) => (
          <SelectItem key={r.code} value={r.code}>
            {r.name}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  )
}
