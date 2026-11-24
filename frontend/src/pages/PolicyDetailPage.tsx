import type { ReactNode } from 'react'
import { Link, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { usePolicy } from '@/api/policies'
import { Button } from '@/components/ui/button'
import { Separator } from '@/components/ui/separator'
import { Skeleton } from '@/components/ui/skeleton'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { periodText, regionText, safeUrl, SOURCE_LABEL } from '@/features/policy/format'
import { RuleTree } from '@/features/policy/RuleTree'

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-2">
      <h2 className="text-lg font-semibold">{title}</h2>
      {children}
    </section>
  )
}

function Text({ value }: { value: string | null }) {
  return value ? <p className="whitespace-pre-line leading-relaxed">{value}</p> : null
}

export function PolicyDetailPage() {
  const id = Number(useParams().id)
  const validId = Number.isInteger(id) && id > 0
  const policy = usePolicy(id)

  if (validId && policy.isPending) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-8 w-2/3" />
        <Skeleton className="h-40 w-full" />
      </div>
    )
  }
  if (!policy.data) {
    const failed = policy.isError && !(policy.error instanceof ApiError && policy.error.status === 404)
    return (
      <div className="space-y-4 py-10 text-center">
        <p>{failed ? '정책을 불러오지 못했습니다.' : '정책을 찾을 수 없습니다.'}</p>
        <Button asChild variant="outline">
          <Link to="/policies">목록으로</Link>
        </Button>
      </div>
    )
  }

  const p = policy.data
  const applyUrl = safeUrl(p.applicationUrl)
  return (
    <article className="space-y-6">
      <header className="space-y-2">
        <Link to="/policies" className="text-sm text-muted-foreground hover:underline">
          ← 목록
        </Link>
        <div className="flex items-start justify-between gap-3">
          <h1 className="text-2xl font-bold leading-snug">{p.title}</h1>
          <ApplicationStatusBadge status={p.applicationStatus} />
        </div>
        {p.agencyName && <p className="text-muted-foreground">{p.agencyName}</p>}
      </header>

      <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 text-sm">
        <dt className="text-muted-foreground">모집 기간</dt>
        <dd>{periodText(p.applicationPeriodType, p.applicationStartDate, p.applicationEndDate)}</dd>
        <dt className="text-muted-foreground">대상 지역</dt>
        <dd>{regionText(p.regionScope, p.regions.map((r) => r.name))}</dd>
      </dl>

      {applyUrl && (
        <Button asChild className="w-full sm:w-auto">
          <a href={applyUrl} target="_blank" rel="noopener noreferrer">
            공식 신청 페이지
          </a>
        </Button>
      )}

      <Separator />
      <Section title="자격 조건">
        <RuleTree root={p.eligibility} />
      </Section>
      {p.description && (
        <Section title="정책 소개">
          <Text value={p.description} />
        </Section>
      )}
      {p.supportContent && (
        <Section title="지원 내용">
          <Text value={p.supportContent} />
        </Section>
      )}
      {p.applicationMethod && (
        <Section title="신청 방법">
          <Text value={p.applicationMethod} />
        </Section>
      )}

      <Separator />
      <Section title="출처">
        {p.sources.length === 0 && <p className="text-sm text-muted-foreground">등록된 출처가 없습니다.</p>}
        <ul className="space-y-1 text-sm">
          {p.sources.map((s) => {
            const url = safeUrl(s.sourceUrl)
            return (
              <li key={`${s.sourceCode}-${s.sourceUrl}`} className="flex flex-wrap gap-x-3">
                {url ? (
                  <a href={url} target="_blank" rel="noopener noreferrer" className="underline">
                    {SOURCE_LABEL[s.sourceCode]}
                  </a>
                ) : (
                  <span>{SOURCE_LABEL[s.sourceCode]}</span>
                )}
                {s.lastCheckedAt && (
                  <span className="text-muted-foreground">
                    최종 확인 {new Date(s.lastCheckedAt).toLocaleDateString('ko-KR')}
                  </span>
                )}
              </li>
            )
          })}
        </ul>
        <p className="text-xs text-muted-foreground">
          정책 정보는 바뀔 수 있습니다. 신청 전에 공식 공고를 꼭 확인하세요.
        </p>
      </Section>
    </article>
  )
}
