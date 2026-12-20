import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router'
import { useAuthStatus } from '@/api/auth'
import { usePolicyEligibility } from '@/api/eligibility'
import type { ConditionAnswer, ConditionOutcome, Eligibility, RuleCondition, RuleGroup, SelfCheck } from '@/api/types'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { ATTRIBUTE_LABEL } from '@/features/policy/format'
import { conditionText, OutcomeMark, otherFallback, showsFallback, UNSPECIFIED_TEXT, unspecifiedName, withEtc } from '@/features/policy/RuleTree'
import { ErrorNotice } from '@/components/ErrorNotice'
import { FIXABLE_BY_PROFILE, REASON_LABEL } from './labels'
import { ResultBadge } from './ResultBadge'

// 어떤 이유로 이 결과가 나왔는지 한 문장으로 알려 준다
function summary(e: Eligibility, unsureCount: number, answered: number) {
  if (e.rulesReason) return REASON_LABEL[e.rulesReason]
  if (e.openToAll) return '등록된 자격 조건이 없어요. 본문의 지원 대상을 확인하세요.'
  if (e.result === 'ELIGIBLE') return '내 정보로는 이 정책의 조건을 모두 충족해요.'
  if (e.result === 'INELIGIBLE') {
    return e.region.result === 'FAILED' ? '내 지역은 이 정책의 대상이 아니에요.' : '아래 조건이 내 정보와 맞지 않아요.'
  }
  const parts = [e.region.result !== 'SATISFIED' && '지역', unsureCount > 0 && `조건 ${unsureCount}개`].filter(Boolean)
  if (parts.length === 0) return '확인이 필요한 조건이 있어요.'
  // '지역을', '조건 2개를'처럼 마지막 말에 맞춰 조사를 고른다
  const particle = String(parts[parts.length - 1]).endsWith('개') ? '를' : '을'
  return `${parts.join('과 ')}${particle} 확인해야 해요.${answered > 0 ? ` 그중 ${answered}개는 직접 답했어요.` : ''}`
}

const SELF_CHECK_LABEL: Record<SelfCheck, string> = {
  ALL_CONFIRMED: '남은 조건을 본인이 충족한다고 확인함 — 공식 공고로 최종 확인',
  SOME_DENIED: '해당하지 않는다고 답한 조건이 있어요',
}

function conditionsById(group: RuleGroup | null, into = new Map<number, RuleCondition>()) {
  group?.items.forEach((node) => (node.type === 'GROUP' ? conditionsById(node, into) : into.set(node.id, node)))
  return into
}

// 규칙 트리와 같은 기준: '그 외' 묶음의 '속성=기타' 쪽은 빼고 원문 조건만 해당 라벨로 보여 준다
function fallbackInfo(group: RuleGroup | null, outcomes: Map<number, ConditionOutcome>, into = { hidden: new Set<number>(), labels: new Map<number, string>(), texts: new Map<number, string>() }) {
  const unspecified = group?.items.filter((node): node is RuleCondition => unspecifiedName(node) != null) ?? []
  unspecified.forEach((node, i) => {
    if (i > 0) into.hidden.add(node.id)
    else {
      into.labels.set(node.id, unspecified.map(unspecifiedName).join('·'))
      into.texts.set(node.id, UNSPECIFIED_TEXT)
    }
  })
  group?.items.forEach((node) => {
    if (node.type !== 'GROUP') return
    const etc = withEtc(node)
    if (etc) {
      const text = `${conditionText(etc.known)} 등`
      into.hidden.add(outcomes.get(etc.known.id)?.result === 'FAILED' ? etc.known.id : etc.text.id)
      into.labels.set(etc.text.id, ATTRIBUTE_LABEL[etc.known.attribute])
      into.texts.set(etc.known.id, text).set(etc.text.id, `${text} · 다른 경우도 대상일 수 있어요`)
      return
    }
    const fallback = otherFallback(node)
    if (fallback) {
      into.hidden.add(fallback.hidden.id)
      into.labels.set(fallback.text.id, fallback.label)
      if (!showsFallback(fallback, outcomes)) into.hidden.add(fallback.text.id)
    } else fallbackInfo(node, outcomes, into)
  })
  return into
}

// 미충족을 만든 조건만 모은다. "하나 이상 충족" 묶음은 모두 안 맞을 때만 이유가 된다
function failedIds(node: RuleGroup | RuleCondition, results: Map<number, ConditionOutcome>): number[] {
  if (node.type !== 'GROUP') return results.get(node.id)?.result === 'FAILED' ? [node.id] : []
  const failed = node.items.map((item) => failedIds(item, results))
  return node.operator === 'OR' && failed.some((ids) => ids.length === 0) ? [] : failed.flat()
}

function Frame({ children }: { children: ReactNode }) {
  return <div className="raised space-y-3 rounded-[20px] bg-card p-5">{children}</div>
}

// 정책 상세 위쪽에 붙는 "내 판정". 로그인과 프로필 여부에 따라 안내가 달라진다
export function MyEligibility({
  policyId,
  rules,
  sensitiveAnswers,
}: {
  policyId: number
  rules: RuleGroup | null
  sensitiveAnswers: Record<number, ConditionAnswer>
}) {
  const status = useAuthStatus()
  const { pathname } = useLocation()
  const eligibility = usePolicyEligibility(policyId, status === 'authenticated', sensitiveAnswers)

  if (status === 'anonymous') {
    return (
      <Frame>
        <p className="font-semibold">로그인하면 내 조건으로 이 정책을 받을 수 있는지 알려 드려요.</p>
        <Button asChild variant="outline" className="h-9 px-4">
          <Link to="/login" state={{ from: pathname }}>
            로그인하고 판정 보기
          </Link>
        </Button>
      </Frame>
    )
  }
  if (status === 'loading' || eligibility.isPending) return <Skeleton className="h-24 rounded-[20px] bg-muted" />
  if (eligibility.isError) {
    return <ErrorNotice title="내 판정을 불러오지 못했어요." error={eligibility.error} onRetry={() => eligibility.refetch()} />
  }
  if (eligibility.data === null) {
    return (
      <Frame>
        <p className="font-semibold">내 정보를 입력하면 이 정책을 받을 수 있는지 바로 알려 드려요.</p>
        <Button asChild variant="outline" className="h-9 px-4">
          <Link to="/onboarding" state={{ from: pathname }}>
            내 정보 입력하기
          </Link>
        </Button>
      </Frame>
    )
  }

  const e = eligibility.data
  // 요약의 "조건 n개"가 어떤 조건인지 바로 보이게 한다
  const byId = conditionsById(rules)
  const outcomes = new Map(e.conditions.map((c) => [c.conditionId, c]))
  const { hidden, labels, texts } = fallbackInfo(rules, outcomes)
  const unsure = e.conditions.filter((c) => (c.result === 'UNKNOWN' || c.result === 'MANUAL_REVIEW') && !hidden.has(c.conditionId))
  const answered = unsure.filter((c) => c.userAnswer && c.userAnswer !== 'UNSURE').length
  const failed = new Set(rules ? failedIds(rules, outcomes) : [])
  // 안 맞으면 그 이유만 보여 준다. 확인 필요 조건은 아래 자격 조건에 그대로 있다
  const shown = e.result === 'INELIGIBLE' ? e.conditions.filter((c) => failed.has(c.conditionId) && !hidden.has(c.conditionId)) : unsure
  return (
    <Frame>
      <div className="flex flex-wrap items-center gap-3">
        <span className="text-sm font-bold text-muted-foreground">내 판정</span>
        <ResultBadge result={e.result} openToAll={e.openToAll} className="px-3 py-1.5 text-sm" />
      </div>
      <p className="font-semibold">{summary(e, unsure.length, answered)}</p>
      {e.selfCheck && answered > 0 && (
        <p className="rounded-2xl bg-sky px-4 py-3 text-sm font-semibold text-ink">
          <span className="mr-2 font-bold">본인 확인</span>
          {SELF_CHECK_LABEL[e.selfCheck]}
        </p>
      )}
      <p className="flex items-center gap-2 text-sm">
        <OutcomeMark outcome={e.region} />
        <span className="font-bold">지역</span>
        <span className="text-muted-foreground">{REASON_LABEL[e.region.reason]}</span>
      </p>
      {shown.map((c) => {
        const rule = byId.get(c.conditionId)
        return (
          <p key={c.conditionId} className="flex items-start gap-2 text-sm">
            <OutcomeMark outcome={c} />
            <span className="shrink-0 font-bold">{labels.get(c.conditionId) ?? (rule ? ATTRIBUTE_LABEL[rule.attribute] : '조건')}</span>
            <span className="line-clamp-2 text-muted-foreground">{texts.get(c.conditionId) ?? c.displayText ?? ((rule && conditionText(rule)) || rule?.sourceExcerpt || REASON_LABEL[c.reason])}</span>
          </p>
        )
      })}
      {e.result !== 'INELIGIBLE' && unsure.some((c) => FIXABLE_BY_PROFILE.includes(c.reason)) && (
        <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm">
          <span className="text-muted-foreground">내 정보를 채우면 판정이 더 정확해져요.</span>
          <Link to="/onboarding" state={{ from: pathname }} className="font-semibold text-blue underline underline-offset-4">
            내 정보 입력하기
          </Link>
        </p>
      )}
      <p className="text-xs text-muted-foreground">규칙으로 비교한 결과예요. 최종 자격은 공식 공고에서 확인하세요.</p>
    </Frame>
  )
}
