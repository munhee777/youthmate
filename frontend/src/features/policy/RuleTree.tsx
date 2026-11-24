import type { RuleCondition, RuleGroup } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { ATTRIBUTE_LABEL, valueLabel, wonText } from './format'

function conditionText(c: RuleCondition): string {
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

function Condition({ condition }: { condition: RuleCondition }) {
  const text = conditionText(condition)
  return (
    <li className="space-y-1 py-3 first:pt-0 last:pb-0">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <span className="font-bold">{ATTRIBUTE_LABEL[condition.attribute]}</span>
        {text && <span>{text}</span>}
        {condition.manualReviewRequired && <Badge className="bg-pass/60 text-ink">원문 확인 필요</Badge>}
      </div>
      {condition.sourceExcerpt && (
        <p className="text-sm leading-relaxed whitespace-pre-line text-muted-foreground">{condition.sourceExcerpt}</p>
      )}
    </li>
  )
}

function Group({ group, depth }: { group: RuleGroup; depth: number }) {
  return (
    <div className={depth === 0 ? '' : depth % 2 ? 'rounded-2xl bg-accent px-4 py-3' : 'rounded-2xl bg-card px-4 py-3'}>
      <p className="mb-2 text-sm font-semibold text-muted-foreground">
        {group.operator === 'AND' ? '아래 조건을 모두 충족' : '아래 조건 중 하나 이상 충족'}
      </p>
      <ul className="divide-y divide-border">
        {group.items.map((node, i) =>
          node.type === 'GROUP' ? (
            <li key={`g${i}`} className="py-3 first:pt-0 last:pb-0">
              <Group group={node} depth={depth + 1} />
            </li>
          ) : (
            <Condition key={node.id} condition={node} />
          ),
        )}
      </ul>
    </div>
  )
}

export function RuleTree({ root }: { root: RuleGroup | null }) {
  if (!root) return <p className="text-muted-foreground">자격 조건이 아직 등록되지 않았습니다.</p>
  if (root.items.length === 0) return <p className="text-muted-foreground">별도 자격 조건이 없습니다.</p>
  return <Group group={root} depth={0} />
}
