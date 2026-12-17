import { Link, useSearchParams } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { HeartOffIcon } from 'lucide-react'
import { cn } from 'cn'
import { LIST_PAGE_SIZE, useSavedPolicies } from '@/api/applications'
import { apiRequest } from '@/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { Pager } from '@/features/application/Pager'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { daysLeftText, regionText } from '@/features/policy/format'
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

  return (
    <div className="space-y-6">
      <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">
        관심 정책
        {saved.data && <span className="ml-3 align-middle text-base font-bold text-muted-foreground tabular-nums">{saved.data.totalCount}개</span>}
      </h1>

      {saved.isPending ? (
        <div className="grid gap-4 md:grid-cols-2">
          {Array.from({ length: 4 }, (_, i) => (
            <Skeleton key={i} className="h-32 rounded-[20px] bg-muted" />
          ))}
        </div>
      ) : saved.isError ? (
        <p className="text-destructive">관심 정책을 불러오지 못했습니다. {saved.error.message}</p>
      ) : saved.data.items.length === 0 ? (
        <div className="space-y-4 rounded-[20px] border border-dashed border-ink/20 py-12 text-center">
          <p className="text-muted-foreground">아직 저장한 정책이 없어요. 정책 상세에서 관심 저장을 눌러 보세요.</p>
          <Button asChild variant="outline">
            <Link to="/policies">정책 찾아보기</Link>
          </Button>
        </div>
      ) : (
        <>
          <ul className={cn('grid gap-4 md:grid-cols-2', saved.isPlaceholderData && 'opacity-60')}>
            {saved.data.items.map((p) => {
              const daysLeft = daysLeftText(p.applicationStatus, p.applicationEndDate)
              return (
                <li key={p.id} className="raised relative flex flex-col gap-2 rounded-[20px] bg-card px-5 py-4">
                  <div className="flex items-center gap-2 pr-10">
                    {p.archived ? <Badge className="bg-muted text-muted-foreground">종료된 정책</Badge> : <ApplicationStatusBadge status={p.applicationStatus} />}
                    {daysLeft && <span className="text-xs font-bold text-jade tabular-nums">{daysLeft}</span>}
                  </div>
                  {p.archived ? (
                    <h2 className="text-[1.05rem] leading-snug font-bold text-muted-foreground">{p.title}</h2>
                  ) : (
                    <Link to={`/policies/${p.id}`} className="text-[1.05rem] leading-snug font-bold tracking-[-0.01em] text-pretty outline-none after:absolute after:inset-0 after:rounded-[20px] focus-visible:after:ring-4 focus-visible:after:ring-primary/40">
                      {p.title}
                    </Link>
                  )}
                  <p className="text-sm text-muted-foreground">
                    {[p.agencyName, regionText(p.regionScope, p.regionNames)].filter(Boolean).join(', ')}
                  </p>
                  {(p.applicationStartDate || p.applicationEndDate) && (
                    <p className="text-sm text-muted-foreground tabular-nums">
                      {p.applicationStartDate ?? ''} ~ {p.applicationEndDate ?? ''}
                    </p>
                  )}
                  <Button
                    variant="ghost"
                    size="icon"
                    aria-label={`${p.title} 관심 해제`}
                    disabled={remove.isPending && remove.variables === p.id}
                    onClick={() => remove.mutate(p.id)}
                    className="absolute top-3 right-3 z-10 size-9 rounded-full text-muted-foreground hover:text-destructive"
                  >
                    <HeartOffIcon />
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
