import { Link, useLocation } from 'react-router'
import { useAuthStatus } from '@/api/auth'
import { ApiError } from '@/api/client'
import { useAgreeAiTransfer, useAiSearch, type AiSearch } from '@/api/policies'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AiConsentCard } from '@/features/auth/AiConsentCard'
import { AiWithdrawButton } from '@/features/auth/AiWithdrawButton'
import { PolicyCard } from './PolicyCard'

const notice = 'rounded-[20px] border border-dashed border-ink/25 px-5 py-10 text-center space-y-4'

interface Props {
  search: AiSearch
  onKeywordSearch: () => void
  onClearQueryRegion: () => void
}

export function AiSearchResults({ search, onKeywordSearch, onClearQueryRegion }: Props) {
  const status = useAuthStatus()
  const { pathname, search: query } = useLocation()
  const result = useAiSearch(search, status === 'authenticated' && search.q !== '')
  const agree = useAgreeAiTransfer(() => result.refetch())

  const keywordButton = (
    <Button type="button" variant="outline" onClick={onKeywordSearch}>
      키워드 검색으로 찾기
    </Button>
  )

  if (status === 'loading') return null
  if (status === 'anonymous') {
    return (
      <div className={notice}>
        <p className="font-semibold">AI 검색은 로그인한 뒤 쓸 수 있어요.</p>
        <div className="flex justify-center gap-2">
          <Button asChild>
            <Link to="/login" state={{ from: pathname + query }}>
              로그인
            </Link>
          </Button>
          {keywordButton}
        </div>
      </div>
    )
  }
  if (search.q === '') {
    return (
      <p className={notice}>
        찾고 싶은 지원을 문장으로 적어 보세요. 예: 혼자 사는 대학생인데 월세 도움을 받고 싶어요
      </p>
    )
  }
  if (result.isPending) {
    return (
      <div className="grid gap-5 md:grid-cols-2">
        {/* "해제" 버튼처럼 누른 요소가 사라져도 진행 상황이 읽히게 한다 */}
        <p role="status" className="sr-only">
          검색 결과를 불러오는 중이에요
        </p>
        {Array.from({ length: 4 }, (_, i) => (
          <Skeleton key={i} className="h-36 w-full rounded-[20px] bg-muted" />
        ))}
      </div>
    )
  }
  if (result.isError) {
    const error = result.error
    if (error instanceof ApiError && error.code === 'AI_CONSENT_REQUIRED') {
      return (
        <AiConsentCard
          title="AI 검색을 쓰려면 검색어 해외 전송에 동의해 주세요"
          intro="검색어의 뜻을 해외 AI 업체(OpenAI)가 분석하기 때문에, 입력한 검색어가 국외로 전송됩니다. 동의하지 않아도 키워드 검색은 그대로 쓸 수 있어요."
          onAgree={() => agree.mutate()}
          pending={agree.isPending}
          error={agree.error}
        />
      )
    }
    return (
      <div className={notice}>
        <p role="alert" className="font-semibold text-destructive">{error.message}</p>
        {keywordButton}
      </div>
    )
  }

  const { items, lowRelevance, keywordMatches, eligibilityAvailable, queryRegion, nameKeyword } = result.data
  // 시·군·구로 좁혀도 상위 시·도 대상 정책은 남는다
  const parentRegion = queryRegion?.includes(' ') ? `${queryRegion.split(' ')[0]} 전체·` : ''
  const regionNotice = queryRegion && (
    <p className="flex flex-wrap items-center gap-2 text-sm">
      '{queryRegion}' 기준으로 좁혔어요 ({parentRegion}전국·지역 미지정 정책 포함)
      <Button type="button" variant="outline" size="sm" onClick={onClearQueryRegion} aria-label={`${queryRegion} 지역 필터 해제`}>
        해제
      </Button>
    </p>
  )
  const keywordSection = keywordMatches.length > 0 && (
    <section className="space-y-3">
      <h2 className="text-sm font-semibold">
        {nameKeyword ? `이름에 검색어 또는 '${nameKeyword}' 단어가 들어 있는 정책` : '이름에 검색어가 들어 있는 정책'}{' '}
        <span className="tabular-nums">{keywordMatches.length}</span>개
      </h2>
      <ul className="grid gap-5 md:grid-cols-2">
        {keywordMatches.map((p) => (
          <li key={p.id}>
            <PolicyCard policy={p} />
          </li>
        ))}
      </ul>
    </section>
  )
  const eligibilityNotice = (
    <p className="text-sm text-muted-foreground">
      {eligibilityAvailable ? (
        '"내 판정"은 내 정보와 정책 조건을 규칙으로 비교한 참고용 결과예요. 검색 순위와는 상관없고, 최종 자격은 공식 공고에서 확인하세요.'
      ) : (
        <>
          내 정보를 입력하면 결과마다 받을 수 있는지 함께 보여 드려요.{' '}
          <Link to="/onboarding" state={{ from: pathname + query }} className="font-semibold text-foreground underline underline-offset-2">
            내 정보 입력하기
          </Link>
        </>
      )}
    </p>
  )
  if (items.length === 0) {
    return (
      <>
        {regionNotice}
        {keywordSection && eligibilityNotice}
        {keywordSection}
        <div className={notice}>
          <p className="font-semibold">
            {keywordSection ? '뜻이 가까운 정책은 찾지 못했어요.' : '관련 있는 정책을 찾지 못했어요.'}
          </p>
          <p className="text-muted-foreground">다르게 적거나 필터를 넓혀 보세요.</p>
          {keywordButton}
        </div>
        <AiWithdrawButton />
      </>
    )
  }
  return (
    <>
      {regionNotice}
      {eligibilityNotice}
      {keywordSection}
      <section className="space-y-3">
        <h2 className="text-sm font-semibold">
          검색어와 뜻이 가까운 정책 <span className="tabular-nums">{items.length}</span>개 (최대 20개)
        </h2>
        {lowRelevance && (
          <p className="text-sm text-muted-foreground">
            검색어와 관련이 낮을 수 있어요. 다르게 적거나 키워드 검색을 써 보세요.
          </p>
        )}
        <ul className="grid gap-5 md:grid-cols-2">
          {items.map((p) => (
            <li key={p.id}>
              <PolicyCard policy={p} />
            </li>
          ))}
        </ul>
      </section>
      <AiWithdrawButton />
    </>
  )
}
