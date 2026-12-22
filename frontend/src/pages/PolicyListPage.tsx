import { useSearchParams } from 'react-router'
import { useAuthStatus } from '@/api/auth'
import { useMyResults } from '@/api/eligibility'
import { POLICY_PAGE_SIZE, usePolicies } from '@/api/policies'
import { useMyRegion } from '@/api/profile'
import type { ApplicationStatus, PolicyCategory } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Pager } from '@/components/Pager'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { IncludeClosedToggle } from '@/features/policy/IncludeClosedToggle'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'
import { AiSearchResults } from '@/features/policy/AiSearchResults'
import { PolicyCard } from '@/features/policy/PolicyCard'
import { PolicyFilters, type FilterValues } from '@/features/policy/PolicyFilters'
import { usePageTitle } from '@/lib/usePageTitle'

const STATUSES: readonly string[] = ['OPEN', 'UPCOMING', 'TO_BE_ANNOUNCED', 'CLOSED']
// 상태를 고르지 않으면 마감을 뺀 나머지를 보여 준다
const NOT_CLOSED: ApplicationStatus[] = ['OPEN', 'UPCOMING', 'TO_BE_ANNOUNCED']
const CATEGORIES: readonly string[] = ['JOB', 'HOUSING', 'EDUCATION', 'WELFARE_CULTURE', 'PARTICIPATION']

// 필터를 URL에 두어 새로고침·뒤로 가기·링크 공유에도 같은 목록이 보이게 한다
function readFilters(
  params: URLSearchParams,
): FilterValues & { page: number; ai: boolean; includeClosed: boolean; anyRegion: boolean } {
  return {
    anyRegion: params.get('anyRegion') === '1',
    ai: params.get('mode') === 'ai',
    includeClosed: params.get('closed') === '1',
    keyword: params.get('keyword') ?? '',
    sido: params.get('sido') ?? '',
    sigungu: params.get('sigungu') ?? '',
    statuses: params.getAll('status').filter((s): s is ApplicationStatus => STATUSES.includes(s)),
    categories: params.getAll('category').filter((c): c is PolicyCategory => CATEGORIES.includes(c)),
    page: Math.max(0, Number(params.get('page')) || 0),
  }
}

function writeFilters(values: FilterValues, page: number, ai = false, includeClosed = false, anyRegion = false): URLSearchParams {
  const params = new URLSearchParams()
  if (ai) params.set('mode', 'ai')
  if (includeClosed) params.set('closed', '1')
  if (ai && anyRegion) params.set('anyRegion', '1')
  if (values.keyword) params.set('keyword', values.keyword)
  if (values.sido) params.set('sido', values.sido)
  if (values.sigungu) params.set('sigungu', values.sigungu)
  values.statuses.forEach((s) => params.append('status', s))
  values.categories.forEach((c) => params.append('category', c))
  if (page > 0) params.set('page', String(page))
  return params
}

export function PolicyListPage() {
  usePageTitle('정책 찾기')
  const [params, setSearchParams] = useSearchParams()
  // 필터를 바꿔도 보던 위치를 지킨다. 쪽을 넘길 때만 goToPage가 맨 위로 올린다
  const setParams = (next: URLSearchParams) => setSearchParams(next, { preventScrollReset: true })
  const { page, ai, includeClosed, anyRegion, ...urlFilters } = readFilters(params)
  const myRegion = useMyRegion()
  // 주소에 지역이 없으면 내 지역으로 채운다. 전국 전체를 직접 고르면 region=all이 남아 다시 채우지 않는다
  const regionChosen = !!urlFilters.sido || !!urlFilters.sigungu || params.get('region') === 'all'
  const filters = !regionChosen && myRegion ? { ...urlFilters, sido: myRegion.sido, sigungu: myRegion.sigungu } : urlFilters
  // 내 지역을 아직 모르는 동안은 전국 목록을 먼저 불러오지 않는다
  const regionPending = !regionChosen && myRegion === undefined
  const write = (values: FilterValues, nextPage: number, aiMode = false, closed = false, anyQueryRegion = false) => {
    const next = writeFilters(values, nextPage, aiMode, closed, anyQueryRegion)
    if (myRegion && !values.sido) next.set('region', 'all')
    return next
  }
  const regionCode = filters.sigungu || filters.sido || undefined
  const policies = usePolicies(
    {
      keyword: filters.keyword || undefined,
      regionCode,
      statuses: filters.statuses.length > 0 || includeClosed ? filters.statuses : NOT_CLOSED,
      categories: filters.categories,
      page,
    },
    !regionPending,
  )

  const authenticated = useAuthStatus() === 'authenticated'
  const myResults = useMyResults(policies.data?.items.map((p) => p.id) ?? [], authenticated && !ai)
  const mineById = new Map(myResults.data?.map((r) => [r.policyId, r]))

  // 필터 없는 첫 페이지와 같은 쿼리라 캐시를 같이 쓴다
  const countsClosed = includeClosed || filters.statuses.includes('CLOSED')
  const all = usePolicies({ statuses: countsClosed ? [] : NOT_CLOSED, page: 0 })

  const totalPages = policies.data ? Math.max(1, Math.ceil(policies.data.totalCount / POLICY_PAGE_SIZE)) : 1
  const goToPage = (next: number) => {
    setParams(write(filters, next, false, includeClosed))
    window.scrollTo({ top: 0 })
  }

  const showClosed = (closed: boolean) => setParams(write(filters, 0, false, closed))

  return (
    <div className="space-y-8">
      <section className="space-y-5">
        <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">
          청년 정책 찾기
          <span className="ml-3 align-middle text-base font-bold text-muted-foreground tabular-nums">
            {all.data && `${countsClosed ? '전체' : '마감 제외'} ${all.data.totalCount.toLocaleString('ko-KR')}개`}
          </span>
        </h1>
        {/* AI 모드로 바꾸기만 해서는 유료 호출이 나가지 않게 검색어를 비운다 */}
        <ToggleGroup
          type="single"
          variant="outline"
          value={ai ? 'ai' : 'keyword'}
          onValueChange={(v) => v && setParams(write({ ...filters, keyword: v === 'ai' ? '' : filters.keyword }, 0, v === 'ai', includeClosed))}
          aria-label="검색 방식"
        >
          <ToggleGroupItem value="keyword">키워드 검색</ToggleGroupItem>
          <ToggleGroupItem value="ai">AI 검색</ToggleGroupItem>
        </ToggleGroup>
        {/* 지역 해제는 같은 검색어 안에서만 유지한다 */}
        <PolicyFilters
          key={filters.keyword}
          values={filters}
          onChange={(v) => setParams(write(v, 0, ai, includeClosed, anyRegion && v.keyword === filters.keyword))}
          placeholder={ai ? '찾고 싶은 지원을 문장으로 적어 보세요' : undefined}
        />
      </section>

      {ai && !regionPending ? (
        <>
          {/* 상태를 직접 고르면 서버가 그 값을 따르므로 토글은 상태를 고르지 않았을 때만 의미가 있다 */}
          {filters.statuses.length === 0 && (
            <IncludeClosedToggle checked={includeClosed} onChange={(v) => setParams(write(filters, 0, true, v, anyRegion))} />
          )}
        {/* 지역을 직접 고르면 서버가 해제 값을 보지 않으므로 빼서, 같은 요청이 다른 캐시 키로 또 과금되지 않게 한다 */}
        <AiSearchResults
          search={{ q: filters.keyword, regionCode, statuses: filters.statuses, categories: filters.categories, includeClosed: filters.statuses.length === 0 && includeClosed, ignoreQueryRegion: (anyRegion && !regionCode) || undefined }}
          onClearQueryRegion={() => setParams(write(filters, 0, true, includeClosed, true))}
          onKeywordSearch={() => setParams(write(filters, 0, false, includeClosed))}
        />
        </>
      ) : regionPending || policies.isPending ? (
        <div className="grid gap-5 md:grid-cols-2">
          {Array.from({ length: 6 }, (_, i) => (
            <Skeleton key={i} className="h-36 w-full rounded-[20px] bg-muted" />
          ))}
        </div>
      ) : policies.isError ? (
        <ErrorNotice title="정책을 불러오지 못했어요." error={policies.error} onRetry={() => policies.refetch()} />
      ) : (
        <>
          <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-2">
            <p className="text-sm font-semibold">
              검색 결과 <span className="tabular-nums">{policies.data.totalCount.toLocaleString('ko-KR')}</span>개
            </p>
            {filters.statuses.length === 0 && <IncludeClosedToggle checked={includeClosed} onChange={showClosed} />}
          </div>
          {policies.data.items.length === 0 ? (
            <div className="space-y-4 rounded-[20px] border border-dashed border-ink/25 py-12 text-center text-muted-foreground">
              <p>조건에 맞는 정책이 없습니다. {filters.keyword && '검색어를 줄이거나 '}지역이나 모집 상태를 넓혀 보세요.</p>
              {filters.statuses.length === 0 && !includeClosed && (
                <Button variant="outline" onClick={() => showClosed(true)}>
                  마감된 정책도 보기
                </Button>
              )}
            </div>
          ) : (
            <ul className={`grid gap-5 md:grid-cols-2 ${policies.isPlaceholderData ? 'opacity-60' : ''}`}>
              {policies.data.items.map((p) => (
                <li key={p.id}>
                  <PolicyCard policy={p} mine={mineById.get(p.id)} />
                </li>
              ))}
            </ul>
          )}
          <Pager page={page} totalPages={totalPages} onChange={goToPage} />
        </>
      )}
    </div>
  )
}
