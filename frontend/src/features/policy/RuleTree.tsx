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

// 바로 앞 조건과 같은 내용이라 내 값이 애매할 때만 보여 준다
export function showsFallback({ hidden }: { hidden: RuleCondition }, outcomes: Outcomes) {
  return outcomes?.get(hidden.id)?.result === 'SATISFIED'
}

// '대학 재학, 기타'처럼 뜻을 아는 값과 '기타'가 섞인 묶음. "대학 재학 등" 한 줄로 보여 준다
export function withEtc(group: RuleGroup): { known: RuleCondition; text: RuleCondition } | null {
  const [known, text] = group.items
  const mixed =
    group.operator === 'OR' &&
    group.items.length === 2 &&
    known.type === 'CONDITION' &&
    text.type === 'CONDITION' &&
    known.attribute in FALLBACK_LABEL &&
    text.attribute === 'OTHER' &&
    !!text.sourceExcerpt?.endsWith(', 기타')
  return mixed ? { known, text } : null
}

// 출처가 '학력: 기타'처럼 내용 없이 보낸 조건이면 앞의 이름(학력)을 준다
export function unspecifiedName(node: RuleGroup | RuleCondition): string | null {
  if (node.type !== 'CONDITION' || node.attribute !== 'OTHER') return null
  return node.sourceExcerpt?.match(/^(학력|취업 상태|전공|특화 대상): 기타$/)?.[1] ?? null
}

export const UNSPECIFIED_TEXT = '출처에 자세한 내용이 없어요. 공식 공고에서 확인해 주세요.'

function Condition({
  condition,
  label = ATTRIBUTE_LABEL[condition.attribute],
  outcomes,
  onAnswer,
  etc,
}: {
  condition: RuleCondition
  label?: string
  outcomes: Outcomes
  onAnswer: OnAnswer
  etc?: RuleCondition
}) {
  const text = conditionText(condition) + (etc ? ' 등' : '')
  const own = outcomes?.get(condition.id)
  // 아는 값에 없어도 '기타'에 들 수 있어 미충족 대신 확인 필요로 보여 준다
  const outcome = etc && own?.result === 'FAILED' ? outcomes?.get(etc.id) : own
  return (
    <li className="space-y-1 py-3 first:pt-0 last:pb-0">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        {outcome && <OutcomeMark outcome={outcome} />}
        <span className="font-bold">{label}</span>
        {text && <span>{text}</span>}
        {condition.manualReviewRequired && <Badge className="bg-pass/60 text-ink">원문 확인 필요</Badge>}
      </div>
      {etc && outcome?.result !== 'SATISFIED' && (
        <p className="text-sm leading-relaxed text-muted-foreground">다른 경우도 대상일 수 있어요. 공식 공고에서 확인해 주세요.</p>
      )}
      {!etc && (outcome?.displayText ? (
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
      ))}
      {outcome && outcome.result !== 'SATISFIED' && !(etc && outcome.result === 'MANUAL_REVIEW') && <OutcomeNote outcome={outcome} />}
      {!etc && outcome?.questionKind && onAnswer && (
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
  // 내용 없이 '기타'만 온 조건은 이름을 모아 한 줄로 보여 준다
  const unspecified = group.items.filter((node): node is RuleCondition => unspecifiedName(node) != null)
  const unspecifiedOutcome = unspecified.length > 0 ? outcomes?.get(unspecified[0].id) : undefined
  const items = group.items.filter((node) => {
    if (unspecifiedName(node)) return false
    const fallback = node.type === 'GROUP' ? otherFallback(node) : null
    return !fallback || showsFallback(fallback, outcomes)
  })
  // 숨기고 하나만 남은 묶음은 "하나 이상 충족" 상자 없이 조건만 보여 준다
  const only = items.length === 1 && unspecified.length === 0 && items.length < group.items.length ? items[0] : null
  if (depth > 0 && only?.type === 'CONDITION') return <ul><Condition condition={only} outcomes={outcomes} onAnswer={onAnswer} /></ul>

  return (
    <div className={depth === 0 ? '' : depth % 2 ? 'rounded-2xl bg-accent px-4 py-3' : 'rounded-2xl bg-card px-4 py-3'}>
      <p className="mb-2 text-sm font-semibold text-muted-foreground">
        {group.operator === 'AND' ? '아래 조건을 모두 충족' : '아래 조건 중 하나 이상 충족'}
      </p>
      <ul className="divide-y divide-border">
        {items.map((node, i) => {
          const fallback = node.type === 'GROUP' ? otherFallback(node) : null
          const etc = node.type === 'GROUP' ? withEtc(node) : null
          if (etc) return <Condition key={etc.known.id} condition={etc.known} etc={etc.text} outcomes={outcomes} onAnswer={onAnswer} />
          if (fallback) return <Condition key={fallback.text.id} condition={fallback.text} label={fallback.label} outcomes={outcomes} onAnswer={onAnswer} />
          return node.type === 'GROUP' ? (
            <li key={`g${i}`} className="py-3 first:pt-0 last:pb-0">
              <Group group={node} depth={depth + 1} outcomes={outcomes} onAnswer={onAnswer} />
            </li>
          ) : (
            <Condition key={node.id} condition={node} outcomes={outcomes} onAnswer={onAnswer} />
          )
        })}
        {unspecified.length > 0 && (
          <li className="space-y-1 py-3 first:pt-0 last:pb-0">
            <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
              {unspecifiedOutcome && <OutcomeMark outcome={unspecifiedOutcome} />}
              <span className="font-bold">{unspecified.map(unspecifiedName).join('·')}</span>
            </div>
            <p className="text-sm leading-relaxed text-muted-foreground">{UNSPECIFIED_TEXT}</p>
          </li>
        )}
      </ul>
    </div>
  )
}

export function RuleTree({ root, outcomes, onAnswer }: { root: RuleGroup | null; outcomes?: Outcomes; onAnswer?: OnAnswer }) {
  if (!root) return <p className="text-muted-foreground">자격 조건이 아직 등록되지 않았습니다.</p>
  if (root.items.length === 0) return <p className="text-muted-foreground">등록된 자격 조건이 없습니다. 본문의 지원 대상을 확인하세요.</p>
  return <Group group={root} depth={0} outcomes={outcomes} onAnswer={onAnswer} />
}
