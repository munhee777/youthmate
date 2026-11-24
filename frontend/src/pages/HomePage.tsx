import { useRef, type ReactNode } from 'react'
import { Link } from 'react-router'
import { ChevronLeftIcon, ChevronRightIcon } from 'lucide-react'
import { usePolicies } from '@/api/policies'
import type { PolicySummary } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { CategoryShelf } from '@/features/home/CategoryShelf'
import { HeroPassStack } from '@/features/home/HeroPassStack'
import { HomeSearchBar } from '@/features/home/HomeSearchBar'
import { PolicyTile } from '@/features/policy/PolicyTile'

function Shelf({ title, more, policies }: { title: string; more: string; policies: PolicySummary[] | undefined }) {
  const track = useRef<HTMLDivElement>(null)
  const slide = (direction: 1 | -1) => track.current?.scrollBy({ left: direction * 520, behavior: 'smooth' })

  return (
    <section className="space-y-4">
      <div className="flex items-center justify-between gap-4">
        <h2 className="text-2xl font-black tracking-[-0.03em]">{title}</h2>
        <div className="flex items-center gap-2">
          <Link to={more} className="mr-2 text-sm font-bold text-muted-foreground hover:text-foreground">
            전체 보기
          </Link>
          <Button variant="outline" size="icon" className="hidden size-9 rounded-full sm:inline-flex" onClick={() => slide(-1)} aria-label={`${title} 이전`}>
            <ChevronLeftIcon />
          </Button>
          <Button variant="outline" size="icon" className="hidden size-9 rounded-full sm:inline-flex" onClick={() => slide(1)} aria-label={`${title} 다음`}>
            <ChevronRightIcon />
          </Button>
        </div>
      </div>
      {/* 오른쪽 두께 그림자가 잘리지 않게 아래·오른쪽 여백을 둔다 */}
      <div ref={track} className="-mx-4 flex snap-x gap-4 overflow-x-auto px-4 pt-1 pb-4 [scrollbar-width:none]">
        {policies
          ? policies.map((p) => <PolicyTile key={p.id} policy={p} />)
          : Array.from({ length: 4 }, (_, i) => <Skeleton key={i} className="h-56 w-60 shrink-0 rounded-[24px] bg-muted" />)}
      </div>
    </section>
  )
}

function HeroCopy({ total }: { total: ReactNode }) {
  return (
    <div className="space-y-4">
      <h1 className="text-[clamp(2rem,4.6vw,3.4rem)] leading-[1.1] font-black tracking-[-0.045em] text-balance text-white">
        놓치고 있던 청년 혜택,
        <br />
        {total} 중에 내 것 찾기
      </h1>
      <p className="max-w-md text-base leading-relaxed text-white/75 sm:text-lg">
        흩어져 있는 정부·지자체 청년 정책을 한곳에서 보고, 마감 전에 챙기세요.
      </p>
    </div>
  )
}

export function HomePage() {
  const all = usePolicies({ statuses: [], page: 0 })
  const closing = usePolicies({ statuses: ['OPEN'], page: 0, size: 10 })
  const upcoming = usePolicies({ statuses: ['UPCOMING'], page: 0, size: 10 })
  const total = all.data ? `${all.data.totalCount.toLocaleString('ko-KR')}개` : '수천 개'

  return (
    <div className="space-y-14">
      <div>
        <section className="relative overflow-hidden rounded-[32px] bg-ink px-6 pt-10 pb-20 sm:px-10 sm:pt-14 sm:pb-24">
          <div
            aria-hidden
            className="absolute inset-0 opacity-[0.08] [background-image:radial-gradient(white_1px,transparent_1px)] [background-size:22px_22px]"
          />
          <div className="relative grid items-center gap-10 md:grid-cols-[1.15fr_1fr]">
            <HeroCopy total={total} />
            <div className="flex justify-center md:justify-end">
              {closing.data && <HeroPassStack policies={closing.data.items} />}
            </div>
          </div>
        </section>
        <div className="relative -mt-10 px-3 sm:px-8">
          <HomeSearchBar />
        </div>
      </div>

      <CategoryShelf />
      <Shelf title="마감 임박" more="/policies?status=OPEN" policies={closing.data?.items} />
      <Shelf title="곧 모집 시작" more="/policies?status=UPCOMING" policies={upcoming.data?.items} />
    </div>
  )
}
