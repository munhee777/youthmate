import type { ApplicationStatus } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { APPLICATION_STATUS_LABEL } from './format'

const STYLE: Record<ApplicationStatus, string> = {
  OPEN: 'bg-jade text-white',
  UPCOMING: 'bg-sky text-ink',
  TO_BE_ANNOUNCED: 'bg-accent text-ink',
  CLOSED: 'bg-muted text-muted-foreground',
}

export function ApplicationStatusBadge({ status }: { status: ApplicationStatus }) {
  return <Badge className={STYLE[status]}>{APPLICATION_STATUS_LABEL[status]}</Badge>
}
