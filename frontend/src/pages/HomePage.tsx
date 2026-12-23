import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { ChevronLeftIcon, ChevronRightIcon } from 'lucide-react'
import { useCategoryCounts, usePolicies } from '@/api/policies'
import { useMyRegion } from '@/api/profile'
import type { PolicySummary } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { HomeSearchBar } from '@/features/home/HomeSearchBar'
import { JourneyNav } from '@/features/home/JourneyNav'
import { StationCard } from '@/features/home/StationCard'
import { VillageBackdrop } from '@/features/home/village/VillageBackdrop'
import { CATEGORY, CATEGORY_ORDER, daysUntilEnd } from '@/features/policy/format'
import { PolicyTile } from '@/features/policy/PolicyTile'
import { usePageTitle } from '@/lib/usePageTitle'

const NAV_LABELS = ['시작', ...CATEGORY_ORDER.map((c) => CATEGORY[c].label), '둘러보기']
const CLOSING_SOON_DAYS = 30

interface ShelfProps {
  title: string
  more: string
  policies: PolicySummary[] | undefined
  error: Error | null
  onRetry: () => void
}

function Shelf({ title, more, policies, error, onRetry }: ShelfProps) {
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
      {!policies && error ? (
        <ErrorNotice title="정책을 불러오지 못했어요." error={error} onRetry={onRetry} />
      ) : (
        // 아래로 퍼지는 그림자가 잘리지 않게 여백을 둔다
        <div ref={track} className="-mx-4 flex snap-x gap-4 overflow-x-auto px-4 pt-1 pb-8 [scrollbar-width:none]">
          {policies?.length === 0 && <p className="px-1 py-8 text-muted-foreground">지금 보여 줄 정책이 없어요.</p>}
          {policies
            ? policies.map((p) => <PolicyTile key={p.id} policy={p} />)
            : Array.from({ length: 4 }, (_, i) => <Skeleton key={i} className="h-56 w-60 shrink-0 rounded-[24px] bg-muted" />)}
        </div>
      )}
    </section>
  )
}

// 분야 구간은 모바일에서 카드를 화면 아래쪽에 두어 위쪽에 건물이 보이게 한다
const STOP_LAYOUT = {
  station: 'items-start pt-[60svh] md:items-center md:pt-0',
  center: 'items-center',
  low: 'items-start pt-[42svh]',
}

function Stop({ children, sectionRef, layout = 'station' }: { children: ReactNode; sectionRef: (el: HTMLElement | null) => void; layout?: keyof typeof STOP_LAYOUT }) {
  return (
    <section ref={sectionRef} className={`flex min-h-[135svh] ${STOP_LAYOUT[layout]}`}>
      <div className="mx-auto w-full max-w-6xl px-4">{children}</div>
    </section>
  )
}

// 각 구간의 가운데가 화면 가운데에 오면 그 지점에 도착한 것으로 보고, 사이에서는 비율로 나눈다
function stopFromScroll(sections: (HTMLElement | null)[]) {
  const centers = sections.map((s) => (s ? s.getBoundingClientRect().top + s.offsetHeight / 2 - window.innerHeight / 2 : 0))
  if (centers[0] >= 0) return 0
  for (let k = 0; k < centers.length - 1; k++) {
    if (centers[k + 1] > 0) return k + -centers[k] / (centers[k + 1] - centers[k])
  }
  return centers.length - 1
}

export function HomePage() {
  usePageTitle()
  const open = usePolicies({ statuses: ['OPEN'], page: 0 })
  const counts = useCategoryCounts()
  const myRegion = useMyRegion()
  const regionCode = myRegion?.sigungu
  const closing = usePolicies({ statuses: ['OPEN'], regionCode, page: 0, size: 10 }, myRegion !== undefined)
  const upcoming = usePolicies({ statuses: ['UPCOMING'], regionCode, page: 0, size: 10 }, myRegion !== undefined)
  // 마감일 순 목록이라 임박한 정책이 적으면 몇 년 뒤 마감이나 상시 모집까지 따라온다
  const closingSoon = closing.data?.items.filter((p) => (daysUntilEnd(p.applicationStatus, p.applicationEndDate) ?? Infinity) <= CLOSING_SOON_DAYS)
  const total = open.data ? `${open.data.totalCount.toLocaleString('ko-KR')}개` : '수천 개'

  const journeyRef = useRef<HTMLDivElement>(null)
  const sections = useRef<(HTMLElement | null)[]>([])
  const stopRef = useRef(0)
  const [activeStop, setActiveStop] = useState(0)
  const [inJourney, setInJourney] = useState(true)

  useEffect(() => {
    const update = () => {
      const stop = stopFromScroll(sections.current)
      stopRef.current = stop
      setActiveStop(Math.round(stop))
      const bottom = journeyRef.current?.getBoundingClientRect().bottom ?? 0
      setInJourney(bottom > window.innerHeight * 0.6)
    }
    update()
    window.addEventListener('scroll', update, { passive: true })
    window.addEventListener('resize', update)
    return () => {
      window.removeEventListener('scroll', update)
      window.removeEventListener('resize', update)
    }
  }, [])

  const goTo = (index: number) => {
    const smooth = !window.matchMedia('(prefers-reduced-motion: reduce)').matches
    sections.current[index]?.scrollIntoView({ behavior: smooth ? 'smooth' : 'auto', block: 'center' })
  }
  const sectionRef = (index: number) => (el: HTMLElement | null) => {
    sections.current[index] = el
  }

  return (
    <>
      <div ref={journeyRef} className="relative -mt-16">
        <div className="sticky top-0 h-svh overflow-hidden">
          <VillageBackdrop stopRef={stopRef} active={inJourney} />
        </div>

        <div className="relative -mt-[100svh]">
          <Stop sectionRef={sectionRef(0)} layout="center">
            <div className="glass mx-auto max-w-3xl space-y-6 rounded-[32px] p-6 text-center sm:p-10">
              <h1 className="text-[clamp(2rem,5vw,3.4rem)] leading-[1.12] font-black tracking-[-0.045em] text-balance">
                놓치고 있던 청년 혜택,
                <br />
                {total} 중에 내 것 찾기
              </h1>
              <p className="mx-auto max-w-lg text-base leading-relaxed text-balance text-ink/75 sm:text-lg">
                스크롤을 내리면 분야별로 마을을 둘러볼 수 있어요.
                <br />
                바로 찾고 싶다면 검색해 보세요.
              </p>
              <div className="text-left">
                <HomeSearchBar />
              </div>
            </div>
          </Stop>

          {CATEGORY_ORDER.map((category, i) => (
            <Stop key={category} sectionRef={sectionRef(i + 1)}>
              <StationCard category={category} openCount={counts.data?.find((c) => c.category === category)?.openCount} />
            </Stop>
          ))}

          <Stop sectionRef={sectionRef(CATEGORY_ORDER.length + 1)} layout="low">
            <div className="glass mx-auto max-w-xl space-y-5 rounded-[32px] p-8 text-center sm:p-10">
              <h2 className="text-[clamp(1.6rem,3.6vw,2.4rem)] leading-tight font-black tracking-[-0.04em] text-balance">
                이제 마감 전에 챙길 차례예요
              </h2>
              <p className="leading-relaxed text-ink/75">지금 신청할 수 있는 정책부터 확인해 보세요.</p>
              <div className="flex flex-col justify-center gap-3 sm:flex-row">
                <Button asChild>
                  <Link to="/policies?status=OPEN">모집 중인 정책 보기</Link>
                </Button>
                <Button asChild variant="outline">
                  <Link to="/policies">전체 정책 검색</Link>
                </Button>
              </div>
            </div>
          </Stop>
        </div>
      </div>

      <JourneyNav labels={NAV_LABELS} active={activeStop} visible={inJourney} onSelect={goTo} />

      <div className="mx-auto max-w-6xl space-y-10 px-4 pt-16 pb-20">
        {closingSoon?.length !== 0 && (
          <Shelf title="마감 임박" more="/policies?status=OPEN" policies={closingSoon} error={closing.error} onRetry={() => closing.refetch()} />
        )}
        <Shelf title="곧 모집 시작" more="/policies?status=UPCOMING" policies={upcoming.data?.items} error={upcoming.error} onRetry={() => upcoming.refetch()} />
      </div>
    </>
  )
}
