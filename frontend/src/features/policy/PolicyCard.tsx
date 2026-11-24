import { Link } from 'react-router'
import type { PolicySummary } from '@/api/types'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { ApplicationStatusBadge } from './ApplicationStatusBadge'
import { regionText } from './format'

export function PolicyCard({ policy }: { policy: PolicySummary }) {
  const period =
    policy.applicationStartDate || policy.applicationEndDate
      ? `${policy.applicationStartDate ?? ''} ~ ${policy.applicationEndDate ?? ''}`
      : null

  return (
    <Link to={`/policies/${policy.id}`} className="block rounded-xl focus-visible:ring-2 focus-visible:ring-ring">
      <Card className="transition-colors hover:bg-muted/50">
        <CardHeader>
          <div className="flex items-start justify-between gap-3">
            <CardTitle className="leading-snug">{policy.title}</CardTitle>
            <ApplicationStatusBadge status={policy.applicationStatus} />
          </div>
          {policy.agencyName && <CardDescription>{policy.agencyName}</CardDescription>}
        </CardHeader>
        <CardContent className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted-foreground">
          <span>{regionText(policy.regionScope, policy.regionNames)}</span>
          {period && <span>{period}</span>}
        </CardContent>
      </Card>
    </Link>
  )
}
