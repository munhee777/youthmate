import { Link, useLocation } from 'react-router'
import { cn } from 'cn'
import type { ConditionAnswer, ConditionOutcome, Outcome, RuleCondition, RuleGroup } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { ConditionQuestion } from '@/features/eligibility/ConditionQuestion'
import { CONDITION_META, FIXABLE_BY_PROFILE, REASON_LABEL } from '@/features/eligibility/labels'
import { ATTRIBUTE_LABEL, valueLabel, wonText } from './format'

export function conditionText(c: RuleCondition): string {
  const unit = (n: number) => {
    if (c.attribute === 'AGE') return `만 ${n}세`
    if (c.attribute === 'HOUSEHOLD_SIZE') return `${n}명`
    return wonText(n)
  }
  switch (c.operator) {
    case 'BETWEEN':
      return c.value != null && c.valueUpper != null ? `${unit(c.value)} ~ ${unit(c.valueUpper)}` : ''
    case 'GTE':
      return c.value != null ? `${unit(c.value)} 이상` : ''
    case 'LTE':
      return c.value != null ? `${unit(c.value)} 이하` : ''
    case 'EQ':
      return c.value != null ? unit(c.value) : ''
    case 'IN':
      return c.values.map(valueLabel).join(', ')
    default:
      return ''
  }
}

type Outcomes = Map<number, ConditionOutcome> | undefined
type OnAnswer = ((outcome: ConditionOutcome, answer: ConditionAnswer | null) => void) | undefined

// 내 판정이 있으면 조건 옆에 결과와 이유를 붙인다
function OutcomeNote({ outcome }: { outcome: Outcome }) {
  const { pathname } = useLocation()
  return (
    <p className="flex flex-wrap items-center gap-x-2 text-sm font-semibold">
      <span>{REASON_LABEL[outcome.reason]}</span>
      {FIXABLE_BY_PROFILE.includes(outcome.reason) && (
        <Link to="/onboarding" state={{ from: pathname }} className="text-blue underline underline-offset-4">
          내 정보 입력
        </Link>
      )}
    </p>
  )
}

export function OutcomeMark({ outcome }: { outcome: Outcome }) {
  const meta = CONDITION_META[outcome.result]
  return (
    <span
      title={meta.label}
      className={cn('grid size-6 shrink-0 place-items-center rounded-full text-xs font-black', meta.tone)}
    >
      <span aria-hidden>{meta.mark}</span>
      <span className="sr-only">{meta.label}</span>
    </span>
  )
}

const FALLBACK_LABEL: Record<string, string> = {
  EMPLOYMENT_STATUS: '그 외 취업 상태',
  EDUCATION_LEVEL: '그 외 학력',
  MARITAL_STATUS: '그 외 혼인 상태',
}

// 수집기가 '기타'처럼 애매한 프로필 값을 위해 붙이는 [속성=애매한 값 + 원문 조건] 묶음. 사용자에겐 원문 조건 한 줄이면 된다
export function otherFallback(group: RuleGroup): { text: RuleCondition; hidden: RuleCondition; label: string } | null {
  const [status, text] = group.items
  const isFallback =
    group.operator === 'AND' &&
    group.items.length === 2 &&
    status.type === 'CONDITION' &&
    text.type === 'CONDITION' &&
    status.attribute in FALLBACK_LABEL &&
    status.values.includes('OTHER') &&
    text.attribute === 'OTHER'
  return isFallback ? { text, hidden: status, label: FALLBACK_LABEL[status.attribute] } : null
}

// 바로 앞 조건과 같은 내용이라 내 값이 애매할 때만 보여 준다. 원문에 '기타'가 있으면 앞 조건에 없는 내용이라 남긴다
export function showsFallback({ text, hidden }: { text: RuleCondition; hidden: RuleCondition }, outcomes: Outcomes) {
  const result = outcomes?.get(hidden.id)?.result
  return result === 'SATISFIED' || (result !== 'FAILED' && !!text.sourceExcerpt?.includes('기타'))
}

function Condition({
  condition,
  label = ATTRIBUTE_LABEL[condition.attribute],
  outcomes,
  onAnswer,
}: {
  condition: RuleCondition
  label?: string
  outcomes: Outcomes
  onAnswer: OnAnswer
}) {
  const text = conditionText(condition)
  const outcome = outcomes?.get(condition.id)
  return (
    <li className="space-y-1 py-3 first:pt-0 last:pb-0">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        {outcome && <OutcomeMark outcome={outcome} />}
        <span className="font-bold">{label}</span>
        {text && <span>{text}</span>}
        {condition.manualReviewRequired && <Badge className="bg-pass/60 text-ink">원문 확인 필요</Badge>}
      </div>
      {outcome?.displayText ? (
        <>
          <p className="text-sm leading-relaxed whitespace-pre-line text-muted-foreground">{outcome.displayText}</p>
          {outcome.sourceText && outcome.sourceText !== outcome.displayText && (
            <details className="text-sm text-muted-foreground">
              <summary className="cursor-pointer font-bold">원문 보기</summary>
              <p className="mt-1 leading-relaxed whitespace-pre-line">{outcome.sourceText}</p>
            </details>
          )}
        </>
      ) : (
        condition.sourceExcerpt && (
          <p className="text-sm leading-relaxed whitespace-pre-line text-muted-foreground">{condition.sourceExcerpt}</p>
        )
      )}
      {outcome && outcome.result !== 'SATISFIED' && <OutcomeNote outcome={outcome} />}
      {outcome?.questionKind && onAnswer && (
        <ConditionQuestion outcome={outcome} onAnswer={(answer) => onAnswer(outcome, answer)} />
      )}
    </li>
  )
}

function Group({
  group,
  depth,
  outcomes,
  onAnswer,
}: {
  group: RuleGroup
  depth: number
  outcomes: Outcomes
  onAnswer: OnAnswer
}) {
  const items = group.items.filter((node) => {
    const fallback = node.type === 'GROUP' ? otherFallback(node) : null
    return !fallback || showsFallback(fallback, outcomes)
  })
  // 숨기고 하나만 남은 묶음은 "하나 이상 충족" 상자 없이 조건만 보여 준다
  const only = items.length === 1 && items.length < group.items.length ? items[0] : null
  if (depth > 0 && only?.type === 'CONDITION') return <ul><Condition condition={only} outcomes={outcomes} onAnswer={onAnswer} /></ul>

  return (
    <div className={depth === 0 ? '' : depth % 2 ? 'rounded-2xl bg-accent px-4 py-3' : 'rounded-2xl bg-card px-4 py-3'}>
      <p className="mb-2 text-sm font-semibold text-muted-foreground">
        {group.operator === 'AND' ? '아래 조건을 모두 충족' : '아래 조건 중 하나 이상 충족'}
      </p>
      <ul className="divide-y divide-border">
        {items.map((node, i) => {
          const fallback = node.type === 'GROUP' ? otherFallback(node) : null
          if (fallback) return <Condition key={fallback.text.id} condition={fallback.text} label={fallback.label} outcomes={outcomes} onAnswer={onAnswer} />
          return node.type === 'GROUP' ? (
            <li key={`g${i}`} className="py-3 first:pt-0 last:pb-0">
              <Group group={node} depth={depth + 1} outcomes={outcomes} onAnswer={onAnswer} />
            </li>
          ) : (
            <Condition key={node.id} condition={node} outcomes={outcomes} onAnswer={onAnswer} />
          )
        })}
      </ul>
    </div>
  )
}

export function RuleTree({ root, outcomes, onAnswer }: { root: RuleGroup | null; outcomes?: Outcomes; onAnswer?: OnAnswer }) {
  if (!root) return <p className="text-muted-foreground">자격 조건이 아직 등록되지 않았습니다.</p>
  if (root.items.length === 0) return <p className="text-muted-foreground">등록된 자격 조건이 없습니다. 본문의 지원 대상을 확인하세요.</p>
  return <Group group={root} depth={0} outcomes={outcomes} onAnswer={onAnswer} />
}
