import { Link, useSearchParams } from 'react-router'
import { cn } from 'cn'
import { LIST_PAGE_SIZE, useApplications } from '@/api/applications'
import { Button } from '@/components/ui/button'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Skeleton } from '@/components/ui/skeleton'
import { Pager } from '@/components/Pager'
import { ProgressBadge } from '@/features/application/ProgressBadge'
import { FINISHED, IN_PROGRESS } from '@/features/application/progress'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { daysLeftText } from '@/features/policy/format'
import { decodeEntities } from '@/lib/text'
import { usePageTitle } from '@/lib/usePageTitle'

const TABS = [
  { key: 'active', label: '진행 중', statuses: IN_PROGRESS },
  { key: 'done', label: '끝난 신청', statuses: FINISHED },
] as const

export function ApplicationsPage() {
  usePageTitle('내 신청')
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((t) => t.key === params.get('tab')) ?? TABS[0]
  const page = Math.max(0, Number(params.get('page')) || 0)
  const list = useApplications([...tab.statuses], page)
  const totalPages = list.data ? Math.ceil(list.data.totalCount / LIST_PAGE_SIZE) : 1

  const show = (key: string, nextPage = 0) => {
    const search = new URLSearchParams({ tab: key })
    if (nextPage > 0) search.set('page', String(nextPage))
    setParams(search)
  }

  return (
    <div className="space-y-6">
      <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">내 신청</h1>

      <nav aria-label="신청 상태" className="inline-flex gap-1 rounded-full bg-muted/70 p-1.5">
        {TABS.map((t) => (
          <button
            key={t.key}
            type="button"
            onClick={() => show(t.key)}
            aria-current={t.key === tab.key ? 'page' : undefined}
            className={cn(
              'rounded-full px-5 py-2 text-sm font-bold outline-none focus-visible:ring-3 focus-visible:ring-primary/40',
              t.key === tab.key ? 'raised-sm bg-card' : 'text-muted-foreground hover:text-foreground',
            )}
          >
            {t.label}
          </button>
        ))}
      </nav>

      {list.isPending ? (
        <div className="grid gap-4 md:grid-cols-2">
          {Array.from({ length: 4 }, (_, i) => (
            <Skeleton key={i} className="h-28 rounded-[20px] bg-muted" />
          ))}
        </div>
      ) : list.isError ? (
        <ErrorNotice title="신청 목록을 불러오지 못했어요." error={list.error} onRetry={() => list.refetch()} />
      ) : list.data.items.length === 0 ? (
        <div className="space-y-4 rounded-[20px] border border-dashed border-ink/20 py-12 text-center">
          <p className="text-muted-foreground">
            {tab.key === 'active' ? '준비 중인 신청이 없어요. 정책 상세에서 신청 준비를 시작해 보세요.' : '끝난 신청이 없어요.'}
          </p>
          {tab.key === 'active' && (
            <Button asChild variant="outline">
              <Link to="/eligibility">받을 수 있는 정책 보기</Link>
            </Button>
          )}
        </div>
      ) : (
        <>
          <ul className={cn('grid gap-4 md:grid-cols-2', list.isPlaceholderData && 'opacity-60')}>
            {list.data.items.map((a) => {
              const daysLeft = a.status === 'PREPARING' ? daysLeftText(a.applicationStatus, a.applicationEndDate) : null
              return (
                <li key={a.id}>
                  <Link
                    to={`/applications/${a.id}`}
                    className="raised pressable flex h-full flex-col gap-2 rounded-[20px] bg-card px-5 py-4 outline-none focus-visible:ring-4 focus-visible:ring-primary/40"
                  >
                    <div className="flex items-center gap-2">
                      <ProgressBadge status={a.status} />
                      {a.status === 'PREPARING' && a.applicationStatus === 'CLOSED' && <ApplicationStatusBadge status="CLOSED" />}
                      {daysLeft && <span className="text-xs font-bold text-jade tabular-nums">{daysLeft}</span>}
                    </div>
                    <h2 className="text-[1.05rem] leading-snug font-bold tracking-[-0.01em] text-pretty">{decodeEntities(a.title)}</h2>
                    {a.agencyName && <p className="text-sm text-muted-foreground">담당 기관: {a.agencyName}</p>}
                  </Link>
                </li>
              )
            })}
          </ul>
          <Pager page={page} totalPages={totalPages} onChange={(next) => show(tab.key, next)} />
        </>
      )}
    </div>
  )
}
