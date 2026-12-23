import { useState, type MouseEvent, type ReactNode } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { useAuthStatus } from '@/api/auth'
import { useAnswerCondition, usePolicyEligibility } from '@/api/eligibility'
import { usePolicy } from '@/api/policies'
import type { ConditionAnswer, ConditionOutcome } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { PolicyActions } from '@/features/application/PolicyActions'
import { MyEligibility } from '@/features/eligibility/MyEligibility'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { ApplyLinks } from '@/features/policy/ApplyLinks'
import { CATEGORY, daysLeftText, periodText, regionText, safeUrl, SOURCE_LABEL } from '@/features/policy/format'
import { RuleTree } from '@/features/policy/RuleTree'
import { decodeEntities } from '@/lib/text'
import { usePageTitle } from '@/lib/usePageTitle'

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-extrabold tracking-[-0.02em]">{title}</h2>
      {children}
    </section>
  )
}

function Text({ value }: { value: string | null }) {
  return value ? <p className="whitespace-pre-line leading-relaxed">{decodeEntities(value)}</p> : null
}

export function PolicyDetailPage() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const cameInApp = useLocation().key !== 'default'
  // 앱 안에서 들어왔으면 보던 위치로 돌아가고, 주소로 직접 열었으면 목록으로 간다
  const goBack = (e: MouseEvent) => {
    if (!cameInApp || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
    e.preventDefault()
    navigate(-1)
  }
  const validId = Number.isInteger(id) && id > 0
  const policy = usePolicy(id)
  usePageTitle(policy.data ? decodeEntities(policy.data.title) : '정책 상세')
  // MyEligibility와 같은 쿼리라 요청은 한 번만 나가고, 조건별 결과를 규칙 트리에 겹친다
  const signedIn = useAuthStatus() === 'authenticated'
  // 민감 조건의 답은 서버에 저장하지 않으므로 이 화면 상태로만 두고, 정책이 바뀌면 버린다
  const [sensitive, setSensitive] = useState<{ policyId: number; answers: Record<number, ConditionAnswer> }>({
    policyId: id,
    answers: {},
  })
  const sensitiveAnswers = sensitive.policyId === id ? sensitive.answers : {}
  const eligibility = usePolicyEligibility(id, validId && signedIn, sensitiveAnswers)
  const answerCondition = useAnswerCondition(id)
  const onAnswer = (outcome: ConditionOutcome, answer: ConditionAnswer | null) => {
    if (outcome.questionKind !== 'SENSITIVE') {
      answerCondition.mutate({ conditionId: outcome.conditionId, answer })
      return
    }
    const answers = { ...sensitiveAnswers }
    if (answer) answers[outcome.conditionId] = answer
    else delete answers[outcome.conditionId]
    setSensitive({ policyId: id, answers })
  }
  const outcomes = eligibility.data ? new Map(eligibility.data.conditions.map((c) => [c.conditionId, c])) : undefined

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
        {failed ? (
          <ErrorNotice title="정책을 불러오지 못했어요." error={policy.error} onRetry={() => policy.refetch()} />
        ) : (
          <p>정책을 찾을 수 없습니다.</p>
        )}
        <Button asChild variant="outline">
          <Link to="/policies" onClick={goBack}>목록으로</Link>
        </Button>
      </div>
    )
  }

  const p = policy.data
  const daysLeft = daysLeftText(p.applicationStatus, p.applicationEndDate)
  const meta = p.categories[0] ? CATEGORY[p.categories[0]] : null
  const conflicts = [
    p.sources.some((s) => s.ageConflict) && '나이 조건',
    p.sources.some((s) => s.periodConflict) && '신청 기간',
  ].filter(Boolean)
  return (
    <article className="mx-auto max-w-3xl space-y-8">
      <Link to="/policies" onClick={goBack} className="inline-block text-sm font-semibold text-muted-foreground hover:text-foreground">
        ← 목록으로
      </Link>

      <header className="raised overflow-hidden rounded-[28px] bg-card">
        <div
          className="relative space-y-3 overflow-hidden px-6 pt-6 pb-5 sm:px-8 sm:pt-8"
          style={{ backgroundColor: meta?.tint }}
        >
          {meta && (
            <img
              src={meta.icon}
              alt=""
              aria-hidden
              className="pointer-events-none absolute -right-4 -bottom-6 size-32 rotate-[-8deg] opacity-90 drop-shadow-[0_10px_12px_rgb(27_33_66/0.25)] sm:size-40"
            />
          )}
          <div className="flex items-center gap-2">
            <ApplicationStatusBadge status={p.applicationStatus} />
            {daysLeft && <span className="text-sm font-bold text-jade tabular-nums">{daysLeft}</span>}
          </div>
          <h1 className="relative max-w-[80%] text-[clamp(1.5rem,4vw,2.2rem)] leading-tight font-black tracking-[-0.03em] text-balance">
            {decodeEntities(p.title)}
          </h1>
          {p.agencyName && <p className="relative text-ink/70">담당 기관: {p.agencyName}</p>}
          {p.categories.length > 0 && (
            <ul className="relative flex flex-wrap gap-1.5">
              {p.categories.map((c) => (
                <li key={c} className="rounded-full bg-card/70 px-2.5 py-0.5 text-xs font-bold">
                  {CATEGORY[c].label}
                </li>
              ))}
            </ul>
          )}
        </div>
        <div className="space-y-5 border-t border-dashed border-ink/20 px-6 py-5 sm:px-8">
          <dl className="grid grid-cols-[auto_1fr] gap-x-5 gap-y-2 text-sm">
            <dt className="text-muted-foreground">모집 기간</dt>
            <dd className="font-semibold tabular-nums">
              {periodText(p.applicationPeriodType, p.applicationStartDate, p.applicationEndDate, p.businessEndDate)}
            </dd>
            <dt className="text-muted-foreground">대상 지역</dt>
            {/* 200곳이 넘는 정책도 있어 길면 안에서 스크롤하고, 키보드로도 내릴 수 있게 초점을 받는다 */}
            <dd className="max-h-40 overflow-y-auto font-semibold break-keep" tabIndex={p.regions.length > 20 ? 0 : undefined}>
              {p.regionScope === 'INCLUDED_REGIONS' ? p.regions.map((r) => r.name).join(', ') : regionText(p.regionScope, p.regions.map((r) => r.name))}
            </dd>
          </dl>
          <div className="flex flex-wrap items-start gap-2">
            <ApplyLinks applicationUrl={p.applicationUrl} siteUrl={p.siteUrl} noticeUrl={p.noticeUrl} />
            <PolicyActions policyId={p.id} closed={p.applicationStatus === 'CLOSED'} />
          </div>
        </div>
      </header>

      {answerCondition.isError && <p role="alert" className="text-sm font-semibold text-destructive">저장하지 못했어요. 다시 눌러 주세요.</p>}
      <MyEligibility policyId={p.id} rules={p.eligibility} sensitiveAnswers={sensitiveAnswers} />
      <Section title="자격 조건">
        <div className="rounded-[20px] border border-border bg-card p-5">
          <RuleTree root={p.eligibility} outcomes={outcomes} onAnswer={onAnswer} />
        </div>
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

      <Section title="출처">
        {conflicts.length > 0 && (
          <p className="rounded-2xl bg-sky px-4 py-3 text-sm font-semibold text-ink">
            출처마다 {conflicts.join(', ')} 정보가 달라요. 아래 링크에서 공식 공고를 확인하세요.
          </p>
        )}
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
