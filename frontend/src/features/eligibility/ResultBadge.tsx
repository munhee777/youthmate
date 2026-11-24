import { cn } from 'cn'
import type { AssessmentStatus } from '@/api/types'
import { RESULT_META } from './labels'

export function ResultBadge({ result, className }: { result: AssessmentStatus; className?: string }) {
  const meta = RESULT_META[result]
  return (
    <span className={cn('inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-bold', meta.tone, className)}>
      <span aria-hidden className={cn('size-2 rounded-full', meta.dot)} />
      {meta.label}
    </span>
  )
}
