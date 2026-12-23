import { Link } from 'react-router'
import type { Profile } from '@/api/types'
import { Button } from '@/components/ui/button'
import { EMPLOYMENT_OPTIONS } from '@/features/onboarding/questions'

const koreaToday = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })

// 생일이 지났는지까지 따진 만 나이
function koreanAge(dateOfBirth: string) {
  const today = koreaToday()
  const age = Number(today.slice(0, 4)) - Number(dateOfBirth.slice(0, 4))
  return today.slice(5) < dateOfBirth.slice(5) ? age - 1 : age
}

export function ProfileSummary({ profile }: { profile: Profile }) {
  const region = profile.residenceRegion
  const incomeYear = profile.personalIncome.referenceYear
  // 서버는 작년보다 오래된 소득을 판정에 쓰지 않는다
  const incomeOutdated = incomeYear != null && incomeYear < Number(koreaToday().slice(0, 4)) - 1
  const chips = [
    `만 ${koreanAge(profile.dateOfBirth)}세`,
    region.sidoName === region.sigunguName ? region.sidoName : `${region.sidoName} ${region.sigunguName}`,
    EMPLOYMENT_OPTIONS.find((o) => o.value === profile.employmentStatus)?.label ?? '',
  ]

  return (
    <div className="raised flex flex-wrap items-center gap-3 rounded-[20px] bg-card px-5 py-4">
      <span className="text-sm font-bold text-muted-foreground">판정 기준</span>
      <ul className="flex flex-wrap gap-2">
        {chips.map((c) => (
          <li key={c} className="rounded-full bg-accent px-3 py-1 text-sm font-semibold">
            {c}
          </li>
        ))}
      </ul>
      <Button asChild variant="outline" className="ml-auto h-9 px-4">
        <Link to="/onboarding" state={{ from: '/eligibility' }}>
          내 정보 수정
        </Link>
      </Button>
      {incomeOutdated && (
        <p className="basis-full text-sm text-muted-foreground">
          {incomeYear}년 소득은 오래돼서 판정에 쓰지 않아요.{' '}
          <Link to="/onboarding" state={{ from: '/eligibility' }} className="font-semibold text-blue underline underline-offset-4">
            소득 연도를 갱신해 주세요
          </Link>
        </p>
      )}
    </div>
  )
}
