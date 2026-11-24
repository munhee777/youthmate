import type { ApplicationProgress } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { PROGRESS_LABEL, PROGRESS_TONE } from './progress'

export function ProgressBadge({ status }: { status: ApplicationProgress }) {
  return <Badge className={PROGRESS_TONE[status]}>{PROGRESS_LABEL[status]}</Badge>
}
