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
    <li className="space-y-1">
      <div className="flex flex-wrap items-center gap-2">
        <span className="font-medium">{ATTRIBUTE_LABEL[condition.attribute]}</span>
        {text && <span>{text}</span>}
        {condition.manualReviewRequired && <Badge variant="secondary">원문 확인 필요</Badge>}
      </div>
      {condition.sourceExcerpt && (
        <p className="whitespace-pre-line text-sm text-muted-foreground">{condition.sourceExcerpt}</p>
      )}
    </li>
  )
}

function Group({ group }: { group: RuleGroup }) {
  return (
    <div className="space-y-2">
      <p className="text-sm text-muted-foreground">
        {group.operator === 'AND' ? '아래 조건을 모두 충족' : '아래 조건 중 하나 이상 충족'}
      </p>
      <ul className="space-y-3 border-l-2 pl-4">
        {group.items.map((node, i) =>
          node.type === 'GROUP' ? (
            <li key={`g${i}`}>
              <Group group={node} />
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
  return <Group group={root} />
}
