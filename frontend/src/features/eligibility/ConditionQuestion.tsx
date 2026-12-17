import type { ConditionAnswer, ConditionOutcome } from '@/api/types'
import { ToggleGroup, ToggleGroupItem } from '@/components/ui/toggle-group'

const OPTIONS: { value: ConditionAnswer; label: string }[] = [
  { value: 'APPLIES', label: '해당' },
  { value: 'NOT_APPLIES', label: '해당 안 됨' },
  { value: 'UNSURE', label: '모르겠음' },
]

// 확인 필요로 남은 원문 조건에 본인이 답한다. 답은 판정 결과를 바꾸지 않고 "본인 확인" 표시에만 쓴다
export function ConditionQuestion({
  outcome,
  onAnswer,
}: {
  outcome: ConditionOutcome
  onAnswer: (answer: ConditionAnswer | null) => void
}) {
  if (outcome.questionKind === 'NOT_ASKABLE') {
    return <p className="text-sm font-semibold">공식 공고에서 확인해 주세요.</p>
  }
  const label = outcome.exclusion ? '제외 대상에 해당하나요?' : '나에게 해당하나요?'
  return (
    <fieldset className="space-y-2 pt-1">
      <legend className="text-sm font-bold">{label}</legend>
      <ToggleGroup
        type="single"
        variant="outline"
        value={outcome.userAnswer ?? ''}
        onValueChange={(v) => onAnswer(v ? (v as ConditionAnswer) : null)}
        className="flex-wrap justify-start gap-2"
        aria-label={label}
      >
        {OPTIONS.map((o) => (
          <ToggleGroupItem key={o.value} value={o.value} className="h-9 px-4">
            {o.label}
          </ToggleGroupItem>
        ))}
      </ToggleGroup>
      {outcome.questionKind === 'SENSITIVE' ? (
        <p className="text-xs text-muted-foreground">이 답은 저장되지 않고, 이 화면에서만 본인 확인에 쓰여요.</p>
      ) : (
        <p className="text-xs text-muted-foreground">답해도 판정 배지는 바뀌지 않고, '본인 확인' 표시로만 남아요.</p>
      )}
    </fieldset>
  )
}
