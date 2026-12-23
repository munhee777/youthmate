import { Link, useParams } from 'react-router'
import { cn } from 'cn'
import { useApplication } from '@/api/applications'
import { ApiError } from '@/api/client'
import type { ApplicationDetail, ApplicationProgress } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { ChecklistCard } from '@/features/application/ChecklistCard'
import { DraftsSection } from '@/features/application/DraftsSection'
import { PolicySummary } from '@/features/application/PolicySummary'
import { ProgressBadge } from '@/features/application/ProgressBadge'
import { IN_PROGRESS, PROGRESS_LABEL } from '@/features/application/progress'
import { StatusActions } from '@/features/application/StatusActions'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { ApplyLinks } from '@/features/policy/ApplyLinks'
import { daysLeftText } from '@/features/policy/format'
import { decodeEntities } from '@/lib/text'
import { usePageTitle } from '@/lib/usePageTitle'

const dateTime = (iso: string) =>
  new Date(iso).toLocaleString('ko-KR', { timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'short' })
const dateOnly = (iso: string) => new Date(iso).toLocaleDateString('ko-KR', { timeZone: 'Asia/Seoul', dateStyle: 'medium' })

// 준비 중 → 제출함 → 결과. 결과 칸에는 선정·미선정을 그대로 쓴다
function Stepper({ status }: { status: ApplicationProgress }) {
  const current = status === 'PREPARING' ? 0 : status === 'SUBMITTED' ? 1 : 2
  const steps = ['준비 중', '제출함', status === 'APPROVED' || status === 'REJECTED' ? PROGRESS_LABEL[status] : '결과']
  return (
    <ol className="grid grid-cols-3 gap-2">
      {steps.map((label, i) => {
        const reached = i <= current
        return (
          <li key={label} className="space-y-2" aria-current={i === current ? 'step' : undefined}>
            <div className={cn('h-2 rounded-full', reached ? (status === 'REJECTED' && i === 2 ? 'bg-muted-foreground/50' : 'bg-primary') : 'bg-muted')} />
            <p className={cn('text-sm font-bold', reached ? 'text-foreground' : 'text-muted-foreground')}>{label}</p>
          </li>
        )
      })}
    </ol>
  )
}

function History({ history }: { history: ApplicationDetail['history'] }) {
  return (
    <ol className="space-y-3 border-l-2 border-border pl-5">
      {[...history].reverse().map((h, i) => (
        <li key={i} className="relative">
          <span aria-hidden className="absolute top-1.5 -left-[27px] size-3 rounded-full bg-primary ring-4 ring-background" />
          <p className="font-semibold">{h.previousStatus ? `${PROGRESS_LABEL[h.previousStatus]} → ${PROGRESS_LABEL[h.newStatus]}` : '신청 준비 시작'}</p>
          <p className="text-sm text-muted-foreground tabular-nums">{dateTime(h.changedAt)}</p>
        </li>
      ))}
    </ol>
  )
}

export function ApplicationDetailPage() {
  const id = Number(useParams().id)
  const validId = Number.isInteger(id) && id > 0
  const detail = useApplication(id, validId)
  usePageTitle(detail.data ? decodeEntities(detail.data.application.title) : '신청 준비')

  if (validId && detail.isError && !(detail.error instanceof ApiError && detail.error.status === 404)) {
    return (
      <div className="space-y-4">
        <ErrorNotice title="신청을 불러오지 못했어요." error={detail.error} onRetry={() => detail.refetch()} />
        <Button asChild variant="outline">
          <Link to="/applications">내 신청으로</Link>
        </Button>
      </div>
    )
  }
  if (!validId || detail.isError) {
    return (
      <div className="space-y-4 py-12 text-center">
        <p className="text-muted-foreground">신청 기록을 찾을 수 없습니다.</p>
        <Button asChild variant="outline">
          <Link to="/applications">내 신청으로</Link>
        </Button>
      </div>
    )
  }
  if (detail.isPending) return <Skeleton className="mx-auto h-96 max-w-3xl rounded-[24px] bg-muted" />

  const { application: a, history } = detail.data
  const daysLeft = daysLeftText(a.applicationStatus, a.applicationEndDate)
  const editable = IN_PROGRESS.includes(a.status)

  return (
    <div className="mx-auto max-w-3xl space-y-8">
      <Link to="/applications" className="text-sm font-bold text-muted-foreground hover:text-foreground">
        ← 내 신청
      </Link>

      <header className="raised space-y-5 rounded-[24px] bg-card p-6 sm:p-8">
        <div className="space-y-2">
          <div className="flex flex-wrap items-center gap-2">
            <ProgressBadge status={a.status} />
            {a.status === 'PREPARING' && a.applicationStatus === 'CLOSED' && <ApplicationStatusBadge status="CLOSED" />}
            {daysLeft && a.status === 'PREPARING' && <span className="text-xs font-bold text-jade tabular-nums">{daysLeft}</span>}
          </div>
          <h1 className="text-[clamp(1.5rem,3.6vw,2rem)] leading-tight font-black tracking-[-0.03em] text-pretty">{decodeEntities(a.title)}</h1>
          {a.agencyName && <p className="text-muted-foreground">담당 기관: {a.agencyName}</p>}
        </div>

        {a.status === 'WITHDRAWN' ? (
          <p className="rounded-[14px] bg-muted px-4 py-3 text-sm font-semibold">
            그만둔 신청이에요. 다시 하려면 정책 상세에서 새로 신청 준비를 시작하세요.
            {!a.archived && (
              <Link to={`/policies/${a.policyId}`} className="ml-2 font-bold text-blue underline underline-offset-4">
                정책 상세 보기
              </Link>
            )}
          </p>
        ) : (
          <Stepper status={a.status} />
        )}

        <StatusActions application={a} />

        <div className="flex flex-wrap gap-2 border-t border-dashed border-ink/15 pt-5">
          <ApplyLinks applicationUrl={a.applicationUrl} siteUrl={a.siteUrl} noticeUrl={a.noticeUrl} />
          {!a.archived && <PolicySummary policyId={a.policyId} />}
        </div>
        <p className="text-xs text-muted-foreground">
          제출 여부는 직접 기록하는 값이에요. 청년핏이 실제 제출을 확인하지는 않아요.
          {a.submittedAt && ` 기록한 제출일: ${dateOnly(a.submittedAt)}`}
        </p>
      </header>

      <section className="space-y-3">
        <h2 className="text-xl font-black tracking-[-0.02em]">체크리스트</h2>
        <ChecklistCard applicationId={a.id} editable={editable} status={a.status} />
      </section>

      <section className="space-y-3">
        <h2 className="text-xl font-black tracking-[-0.02em]">신청서 초안</h2>
        <DraftsSection applicationId={a.id} />
      </section>

      <section className="space-y-3">
        <h2 className="text-xl font-black tracking-[-0.02em]">변경 이력</h2>
        <History history={history} />
      </section>
    </div>
  )
}
