import { Link, useSearchParams } from 'react-router'
import { cn } from 'cn'
import { ELIGIBILITY_PAGE_SIZE, useEligibilityList } from '@/api/eligibility'
import { useProfile } from '@/api/profile'
import type { AssessmentStatus } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { decodeEntities } from '@/lib/text'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { ProfileSummary } from '@/features/eligibility/ProfileSummary'
import { IncludeClosedToggle } from '@/features/policy/IncludeClosedToggle'
import { ResultBadge } from '@/features/eligibility/ResultBadge'
import { RESULT_META, RESULT_ORDER } from '@/features/eligibility/labels'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { daysLeftText } from '@/features/policy/format'
import { usePageTitle } from '@/lib/usePageTitle'

export function EligibilityPage() {
  usePageTitle('내 판정')
  const [params, setParams] = useSearchParams()
  const requested = params.get('result') as AssessmentStatus | null
  const result: AssessmentStatus = requested && RESULT_ORDER.includes(requested) ? requested : 'ELIGIBLE'
  const page = Math.max(0, Number(params.get('page')) || 0)
  const includeClosed = params.get('closed') === '1'

  const profile = useProfile()
  const list = useEligibilityList(result, page, includeClosed, !!profile.data)
  const totalPages = list.data ? Math.max(1, Math.ceil(list.data.totalCount / ELIGIBILITY_PAGE_SIZE)) : 1

  const show = (next: AssessmentStatus, nextPage = 0, closed = includeClosed) => {
    const search = new URLSearchParams({ result: next })
    if (closed) search.set('closed', '1')
    if (nextPage > 0) search.set('page', String(nextPage))
    setParams(search)
    window.scrollTo({ top: 0 })
  }

  if (profile.data === null) {
    return (
      <div className="raised mx-auto max-w-xl space-y-4 rounded-[28px] bg-card p-8 text-center">
        <h1 className="text-2xl font-black tracking-[-0.03em]">내 정보를 먼저 알려 주세요</h1>
        <p className="leading-relaxed text-muted-foreground">생년월일, 사는 곳, 하는 일만 입력하면 정책을 바로 판정해 드려요.</p>
        <Button asChild>
          <Link to="/onboarding" state={{ from: '/eligibility' }}>
            내 정보 입력하기
          </Link>
        </Button>
      </div>
    )
  }

  if (profile.isError) {
    return (
      <div className="space-y-6">
        <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">내 판정 결과</h1>
        <ErrorNotice title="내 정보를 불러오지 못했어요." error={profile.error} onRetry={() => profile.refetch()} />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <header className="space-y-4">
        <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">내 판정 결과</h1>
        {profile.data ? <ProfileSummary profile={profile.data} /> : <Skeleton className="h-16 rounded-[20px] bg-muted" />}
      </header>

      <nav aria-label="판정 결과" className="grid grid-cols-3 gap-2 rounded-[22px] bg-muted/70 p-1.5">
        {RESULT_ORDER.map((r) => (
          <button
            key={r}
            type="button"
            onClick={() => show(r)}
            aria-current={r === result ? 'page' : undefined}
            className={cn(
              'flex flex-col items-center gap-0.5 rounded-[16px] px-2 py-3 text-sm font-bold outline-none transition-colors focus-visible:ring-3 focus-visible:ring-primary/40 sm:text-[0.95rem]',
              r === result ? 'raised-sm bg-card text-foreground' : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <span>{RESULT_META[r].label}</span>
            <span className="text-lg font-black tabular-nums">{list.data ? list.data.counts[r].toLocaleString('ko-KR') : '–'}</span>
          </button>
        ))}
      </nav>

      <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2">
        <p className="text-sm text-muted-foreground">
          정책 조건과 내 정보를 규칙으로 비교한 결과예요. 최종 자격은 공식 공고에서 확인하세요.
          {!includeClosed && ' 이미 마감된 정책은 숨겼어요.'}
        </p>
        <IncludeClosedToggle checked={includeClosed} onChange={(v) => show(result, 0, v)} />
      </div>

      {list.isPending ? (
        <div className="grid gap-4 md:grid-cols-2">
          {Array.from({ length: 6 }, (_, i) => (
            <Skeleton key={i} className="h-28 rounded-[20px] bg-muted" />
          ))}
        </div>
      ) : list.isError ? (
        <ErrorNotice title="판정 결과를 불러오지 못했어요." error={list.error} onRetry={() => list.refetch()} />
      ) : list.data.items.length === 0 ? (
        <div className="space-y-4 rounded-[20px] border border-dashed border-ink/20 py-12 text-center">
          <p className="text-muted-foreground">
            {result === 'ELIGIBLE' ? '아직 바로 받을 수 있는 정책이 없어요. "확인이 필요해요"에서 내 정보를 채우면 늘어날 수 있어요.' : '해당하는 정책이 없어요.'}
          </p>
          <div className="flex flex-wrap justify-center gap-2">
            {result === 'ELIGIBLE' && (
              <Button variant="outline" onClick={() => show('NEEDS_REVIEW')}>
                확인이 필요해요 보기
              </Button>
            )}
            {!includeClosed && (
              <Button variant="outline" onClick={() => show(result, 0, true)}>
                마감된 정책도 보기
              </Button>
            )}
          </div>
        </div>
      ) : (
        <>
          <ul className={cn('grid gap-4 md:grid-cols-2', list.isPlaceholderData && 'opacity-60')}>
            {list.data.items.map((item) => {
              const daysLeft = daysLeftText(item.applicationStatus, item.applicationEndDate)
              return (
                <li key={item.policyId}>
                  <Link
                    to={`/policies/${item.policyId}`}
                    className="raised pressable flex h-full flex-col gap-3 rounded-[20px] bg-card px-5 py-4 outline-none focus-visible:ring-4 focus-visible:ring-primary/40"
                  >
                    <div className="flex items-center gap-2">
                      <ApplicationStatusBadge status={item.applicationStatus} />
                      {daysLeft && <span className="text-xs font-bold text-jade tabular-nums">{daysLeft}</span>}
                      <ResultBadge result={item.result} openToAll={item.openToAll} className="ml-auto" />
                    </div>
                    <h2 className="text-[1.05rem] leading-snug font-bold tracking-[-0.01em] text-pretty">{decodeEntities(item.title)}</h2>
                  </Link>
                </li>
              )
            })}
          </ul>
          <nav className="flex items-center justify-center gap-4 pt-2" aria-label="페이지">
            <Button variant="outline" disabled={page === 0} onClick={() => show(result, page - 1)}>
              이전
            </Button>
            <span className="text-sm tabular-nums">
              {page + 1} / {totalPages}
            </span>
            <Button variant="outline" disabled={page + 1 >= totalPages} onClick={() => show(result, page + 1)}>
              다음
            </Button>
          </nav>
        </>
      )}
    </div>
  )
}
