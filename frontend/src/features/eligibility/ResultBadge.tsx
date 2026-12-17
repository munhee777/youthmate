import { cn } from 'cn'
import type { AssessmentStatus } from '@/api/types'
import { OPEN_TO_ALL_META, RESULT_META } from './labels'

export function ResultBadge({
  result,
  openToAll = false,
  className,
}: {
  result: AssessmentStatus
  openToAll?: boolean
  className?: string
}) {
  const meta = openToAll && result === 'ELIGIBLE' ? OPEN_TO_ALL_META : RESULT_META[result]
  return (
    <span className={cn('inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-bold', meta.tone, className)}>
      <span aria-hidden className={cn('size-2 rounded-full', meta.dot)} />
      {meta.label}
    </span>
  )
}
