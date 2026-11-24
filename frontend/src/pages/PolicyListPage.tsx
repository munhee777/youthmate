import { useSearchParams } from 'react-router'
import { POLICY_PAGE_SIZE, usePolicies } from '@/api/policies'
import type { ApplicationStatus } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { PolicyCard } from '@/features/policy/PolicyCard'
import { PolicyFilters, type FilterValues } from '@/features/policy/PolicyFilters'

const STATUSES: readonly string[] = ['OPEN', 'UPCOMING', 'CLOSED']

// 필터를 URL에 두어 새로고침·뒤로 가기·링크 공유에도 같은 목록이 보이게 한다
function readFilters(params: URLSearchParams): FilterValues & { page: number } {
  return {
    keyword: params.get('keyword') ?? '',
    sido: params.get('sido') ?? '',
    sigungu: params.get('sigungu') ?? '',
    statuses: params.getAll('status').filter((s): s is ApplicationStatus => STATUSES.includes(s)),
    page: Math.max(0, Number(params.get('page')) || 0),
  }
}

function writeFilters(values: FilterValues, page: number): URLSearchParams {
  const params = new URLSearchParams()
  if (values.keyword) params.set('keyword', values.keyword)
  if (values.sido) params.set('sido', values.sido)
  if (values.sigungu) params.set('sigungu', values.sigungu)
  values.statuses.forEach((s) => params.append('status', s))
  if (page > 0) params.set('page', String(page))
  return params
}

export function PolicyListPage() {
  const [params, setParams] = useSearchParams()
  const { page, ...filters } = readFilters(params)
  const policies = usePolicies({
    keyword: filters.keyword || undefined,
    regionCode: filters.sigungu || filters.sido || undefined,
    statuses: filters.statuses,
    page,
  })

  const totalPages = policies.data ? Math.max(1, Math.ceil(policies.data.totalCount / POLICY_PAGE_SIZE)) : 1
  const goToPage = (next: number) => {
    setParams(writeFilters(filters, next))
    window.scrollTo({ top: 0 })
  }

  return (
    <div className="space-y-5">
      <h1 className="text-2xl font-bold">청년 정책 찾기</h1>
      <PolicyFilters key={filters.keyword} values={filters} onChange={(v) => setParams(writeFilters(v, 0))} />

      {policies.isPending ? (
        <div className="space-y-3">
          {Array.from({ length: 5 }, (_, i) => (
            <Skeleton key={i} className="h-28 w-full rounded-xl" />
          ))}
        </div>
      ) : policies.isError ? (
        <p className="text-destructive">정책을 불러오지 못했습니다. {policies.error.message}</p>
      ) : (
        <>
          <p className="text-sm text-muted-foreground">
            {policies.data.totalCount.toLocaleString('ko-KR')}개 정책
          </p>
          {policies.data.items.length === 0 ? (
            <p className="py-10 text-center text-muted-foreground">조건에 맞는 정책이 없습니다.</p>
          ) : (
            <ul className={`space-y-3 ${policies.isPlaceholderData ? 'opacity-60' : ''}`}>
              {policies.data.items.map((p) => (
                <li key={p.id}>
                  <PolicyCard policy={p} />
                </li>
              ))}
            </ul>
          )}
          <nav className="flex items-center justify-center gap-3" aria-label="페이지">
            <Button variant="outline" disabled={page === 0} onClick={() => goToPage(page - 1)}>
              이전
            </Button>
            <span className="text-sm tabular-nums">
              {page + 1} / {totalPages}
            </span>
            <Button variant="outline" disabled={page + 1 >= totalPages} onClick={() => goToPage(page + 1)}>
              다음
            </Button>
          </nav>
        </>
      )}
    </div>
  )
}
