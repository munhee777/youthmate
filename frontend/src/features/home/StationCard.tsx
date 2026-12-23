import { Link } from 'react-router'
import { ArrowRightIcon } from 'lucide-react'
import { usePolicies } from '@/api/policies'
import { useMyRegion } from '@/api/profile'
import type { PolicyCategory } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { CATEGORY, daysLeftText, plausibleDate } from '@/features/policy/format'
import { decodeEntities } from '@/lib/text'

const DESCRIPTION: Record<PolicyCategory, string> = {
  JOB: '취업 준비부터 창업까지, 일을 시작하는 데 드는 비용과 기회를 지원해요.',
  HOUSING: '월세·전세 대출, 청년 주택처럼 살 곳을 마련하는 데 필요한 정책이에요.',
  EDUCATION: '자격증, 교육비, 장학금처럼 배우는 데 드는 비용을 덜어 줘요.',
  WELFARE_CULTURE: '건강, 생활비, 문화생활까지 일상을 챙기는 혜택이에요.',
  PARTICIPATION: '청년 위원회, 정책 제안처럼 목소리를 내고 함께 결정하는 자리예요.',
}

export function StationCard({ category, openCount }: { category: PolicyCategory; openCount: number | undefined }) {
  const meta = CATEGORY[category]
  const myRegion = useMyRegion()
  // 내 지역을 확인하는 동안은 부르지 않아, 전국 목록이 먼저 떴다가 바뀌지 않게 한다
  const open = usePolicies(
    { statuses: ['OPEN'], categories: [category], regionCode: myRegion?.sigungu, page: 0, size: 3 },
    myRegion !== undefined,
  )

  return (
    <div className="glass w-full max-w-md space-y-4 rounded-[28px] p-5 sm:space-y-5 sm:p-8">
      <div className="flex items-center gap-4">
        <span className="grid size-14 shrink-0 place-items-center rounded-2xl" style={{ backgroundColor: meta.tint }}>
          <img src={meta.icon} alt="" className="size-10" />
        </span>
        <div>
          <h2 className="text-[1.9rem] leading-none font-black tracking-[-0.04em]">{meta.label}</h2>
          <p className="mt-1.5 text-sm font-semibold text-muted-foreground tabular-nums">
            {openCount != null ? `전국에서 모집 중 ${openCount.toLocaleString('ko-KR')}개` : ' '}
          </p>
        </div>
      </div>
      <p className="hidden leading-relaxed text-ink/80 sm:block">{DESCRIPTION[category]}</p>

      <div className="space-y-2">
        <p className="text-sm font-bold text-blue">지금 모집 중</p>
        {!open.data && open.isError ? (
          <ErrorNotice title="정책을 불러오지 못했어요." error={open.error} onRetry={() => open.refetch()} />
        ) : (
          <ul className="divide-y divide-border/70 rounded-2xl bg-white/70">
            {open.data
              ? open.data.items.map((p) => (
                  <li key={p.id}>
                    <Link to={`/policies/${p.id}`} className="flex items-center gap-3 px-4 py-2.5 outline-none sm:py-3 hover:bg-accent focus-visible:bg-accent">
                      <span className="flex-1">
                        <span className="line-clamp-1 text-sm font-semibold">{decodeEntities(p.title)}</span>
                        {p.businessEndDate && plausibleDate(p.businessEndDate) && (
                          <span className="block text-xs text-muted-foreground tabular-nums">사업 종료일 {p.businessEndDate}</span>
                        )}
                      </span>
                      <span className="shrink-0 text-xs font-bold text-jade tabular-nums">
                        {daysLeftText(p.applicationStatus, p.applicationEndDate) ?? '상시'}
                      </span>
                    </Link>
                  </li>
                ))
              : Array.from({ length: 3 }, (_, i) => <li key={i} className="h-11 animate-pulse" />)}
            {open.data?.items.length === 0 && <li className="px-4 py-3 text-sm text-muted-foreground">지금 모집 중인 정책이 없어요.</li>}
          </ul>
        )}
      </div>

      <Button asChild className="w-full">
        <Link to={`/policies?category=${category}`}>
          {meta.label} 정책 전체 보기
          <ArrowRightIcon data-icon="inline-end" />
        </Link>
      </Button>
    </div>
  )
}
