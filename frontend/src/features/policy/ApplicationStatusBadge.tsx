import type { ApplicationStatus } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { APPLICATION_STATUS_LABEL } from './format'

const VARIANT = {
  OPEN: 'default',
  UPCOMING: 'secondary',
  CLOSED: 'outline',
} as const

export function ApplicationStatusBadge({ status }: { status: ApplicationStatus }) {
  return <Badge variant={VARIANT[status]}>{APPLICATION_STATUS_LABEL[status]}</Badge>
}
