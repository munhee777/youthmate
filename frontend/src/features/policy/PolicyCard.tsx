import { Link } from 'react-router'
import type { AiSearchItem, MyPolicyResult, PolicySummary } from '@/api/types'
import { ResultBadge } from '@/features/eligibility/ResultBadge'
import { ApplicationStatusBadge } from './ApplicationStatusBadge'
import { decodeEntities } from '@/lib/text'
import { CATEGORY, daysLeftText, regionText, summaryPeriodText } from './format'

export function PolicyCard({ policy, mine }: { policy: PolicySummary | AiSearchItem; mine?: MyPolicyResult }) {
  const myResult = mine?.result ?? ('myResult' in policy ? policy.myResult : null)
  const openToAll = mine ? mine.openToAll : 'openToAll' in policy && policy.openToAll
  const daysLeft = daysLeftText(policy.applicationStatus, policy.applicationEndDate)
  const meta = policy.categories[0] ? CATEGORY[policy.categories[0]] : null
  const period = summaryPeriodText(policy.applicationStatus, policy.applicationStartDate, policy.applicationEndDate, policy.businessEndDate)

  return (
    <Link
      to={`/policies/${policy.id}`}
      className="raised pressable flex h-full flex-col rounded-[20px] bg-card outline-none hover:bg-accent/60 focus-visible:ring-4 focus-visible:ring-primary/40"
    >
      <div className="flex-1 space-y-1.5 px-5 pt-4 pb-3.5">
        <div className="flex items-center gap-2">
          <ApplicationStatusBadge status={policy.applicationStatus} />
          {daysLeft && <span className="text-xs font-bold text-jade tabular-nums">{daysLeft}</span>}
          {meta && (
            <span
              className="ml-auto flex items-center gap-1 rounded-full py-0.5 pr-2.5 pl-1 text-xs font-bold"
              style={{ backgroundColor: meta.tint }}
            >
              <img src={meta.icon} alt="" className="size-5" />
              {meta.label}
            </span>
          )}
        </div>
        <h2 className="text-[1.05rem] leading-snug font-bold tracking-[-0.01em] text-pretty">{decodeEntities(policy.title)}</h2>
        {policy.agencyName && <p className="text-sm text-muted-foreground">담당 기관: {policy.agencyName}</p>}
        {myResult && (
          <p className="flex items-center gap-2 pt-1">
            <span className="text-xs font-semibold text-muted-foreground">내 판정</span>
            <ResultBadge result={myResult} openToAll={openToAll} />
          </p>
        )}
      </div>
      <div className="flex flex-wrap gap-x-4 gap-y-1 border-t border-dashed border-ink/20 px-5 py-3 text-sm text-muted-foreground">
        <span>{regionText(policy.regionScope, policy.regionNames)}</span>
        {period && <span className="tabular-nums">{period}</span>}
      </div>
    </Link>
  )
}
