import { useEffect } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { HeartOffIcon } from 'lucide-react'
import { cn } from 'cn'
import { LIST_PAGE_SIZE, useSavedPolicies } from '@/api/applications'
import { apiRequest } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Skeleton } from '@/components/ui/skeleton'
import { Pager } from '@/components/Pager'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { daysLeftText, regionText, summaryPeriodText } from '@/features/policy/format'
import { decodeEntities } from '@/lib/text'
import { usePageTitle } from '@/lib/usePageTitle'

export function SavedPoliciesPage() {
  usePageTitle('관심 정책')
  const [params, setParams] = useSearchParams()
  const page = Math.max(0, Number(params.get('page')) || 0)
  const saved = useSavedPolicies(page)
  const queryClient = useQueryClient()
  const remove = useMutation({
    mutationFn: (policyId: number) => apiRequest<void>(`/users/me/saved-policies/${policyId}`, { method: 'DELETE', auth: true }),
    onSuccess: (_data, policyId) => {
      queryClient.invalidateQueries({ queryKey: ['saved'] })
      queryClient.invalidateQueries({ queryKey: ['activity', policyId] })
    },
  })
  const totalPages = saved.data ? Math.ceil(saved.data.totalCount / LIST_PAGE_SIZE) : 1
  // 마지막 페이지의 항목을 모두 해제하면 빈 페이지가 남으므로 첫 페이지로 돌린다
  const strandedOnEmptyPage = !!saved.data && saved.data.items.length === 0 && saved.data.totalCount > 0 && page > 0
  // 첫 페이지로 옮겨 가는 동안 이전 데이터(빈 페이지)가 '없음' 문구로 깜빡이지 않게 한다
  const moving = strandedOnEmptyPage || (saved.isPlaceholderData && !!saved.data && saved.data.items.length === 0 && saved.data.totalCount > 0)
  useEffect(() => {
    if (strandedOnEmptyPage) setParams({})
  }, [strandedOnEmptyPage, setParams])

  return (
    <div className="space-y-6">
      <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">
        관심 정책
        {saved.data && <span className="ml-3 align-middle text-base font-bold text-muted-foreground tabular-nums">{saved.data.totalCount}개</span>}
      </h1>

      {saved.isPending || moving ? (
        <div className="grid gap-4 md:grid-cols-2">
          {Array.from({ length: 4 }, (_, i) => (
            <Skeleton key={i} className="h-32 rounded-[20px] bg-muted" />
          ))}
        </div>
      ) : saved.isError ? (
        <ErrorNotice title="관심 정책을 불러오지 못했어요." error={saved.error} onRetry={() => saved.refetch()} />
      ) : saved.data.items.length === 0 ? (
        <div className="space-y-4 rounded-[20px] border border-dashed border-ink/20 py-12 text-center">
          <p className="text-muted-foreground">아직 저장한 정책이 없어요. 정책 상세에서 관심 저장을 눌러 보세요.</p>
          <Button asChild variant="outline">
            <Link to="/policies">정책 찾아보기</Link>
          </Button>
        </div>
      ) : (
        <>
          {remove.isError && <p role="alert" className="text-sm font-semibold text-destructive">해제하지 못했어요. 다시 눌러 주세요.</p>}
          <ul className={cn('grid gap-4 md:grid-cols-2', saved.isPlaceholderData && 'opacity-60')}>
            {saved.data.items.map((p) => {
              const daysLeft = daysLeftText(p.applicationStatus, p.applicationEndDate)
              return (
                <li key={p.id} className="raised relative flex flex-col gap-2 rounded-[20px] bg-card px-5 py-4">
                  <div className="flex items-center gap-2 pr-28">
                    {p.archived ? <Badge className="bg-muted text-muted-foreground">종료된 정책</Badge> : <ApplicationStatusBadge status={p.applicationStatus} />}
                    {daysLeft && <span className="text-xs font-bold text-jade tabular-nums">{daysLeft}</span>}
                  </div>
                  {p.archived ? (
                    <>
                      <h2 className="text-[1.05rem] leading-snug font-bold text-muted-foreground">{decodeEntities(p.title)}</h2>
                      <p className="text-sm text-muted-foreground">종료된 정책이라 상세를 볼 수 없어요.</p>
                    </>
                  ) : (
                    <Link to={`/policies/${p.id}`} className="text-[1.05rem] leading-snug font-bold tracking-[-0.01em] text-pretty outline-none after:absolute after:inset-0 after:rounded-[20px] focus-visible:after:ring-4 focus-visible:after:ring-primary/40">
                      {decodeEntities(p.title)}
                    </Link>
                  )}
                  {p.agencyName && <p className="text-sm text-muted-foreground">담당 기관: {p.agencyName}</p>}
                  <p className="text-sm text-muted-foreground">{regionText(p.regionScope, p.regionNames)}</p>
                  {summaryPeriodText(p.applicationStatus, p.applicationStartDate, p.applicationEndDate) && (
                    <p className="text-sm text-muted-foreground tabular-nums">
                      {summaryPeriodText(p.applicationStatus, p.applicationStartDate, p.applicationEndDate)}
                    </p>
                  )}
                  <Button
                    variant="ghost"
                    size="sm"
                    title="관심 해제"
                    aria-label={`${decodeEntities(p.title)} 관심 해제`}
                    disabled={remove.isPending && remove.variables === p.id}
                    onClick={() => remove.mutate(p.id)}
                    className="absolute top-3 right-3 z-10 h-9 rounded-full px-3 text-muted-foreground hover:text-destructive"
                  >
                    <HeartOffIcon />
                    관심 해제
                  </Button>
                </li>
              )
            })}
          </ul>
          <Pager page={page} totalPages={totalPages} onChange={(next) => setParams(next > 0 ? { page: String(next) } : {})} />
        </>
      )}
    </div>
  )
}
