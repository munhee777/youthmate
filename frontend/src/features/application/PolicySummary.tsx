import { useState } from 'react'
import { Link } from 'react-router'
import { ChevronDownIcon } from 'lucide-react'
import { usePolicy } from '@/api/policies'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { decodeEntities } from '@/lib/text'
import { periodText, regionText } from '@/features/policy/format'

function Block({ title, text }: { title: string; text: string | null }) {
  return text ? (
    <div className="space-y-1">
      <h3 className="text-sm font-bold text-muted-foreground">{title}</h3>
      <p className="leading-relaxed whitespace-pre-line">{decodeEntities(text)}</p>
    </div>
  ) : null
}

// 신청 화면을 벗어나지 않고 정책 내용을 아래에 펼쳐 본다. 자격 판정 등 전체는 정책 상세 페이지로 이어 준다
export function PolicySummary({ policyId }: { policyId: number }) {
  const [open, setOpen] = useState(false)
  const policy = usePolicy(policyId, open)
  const p = policy.data

  return (
    <div className="w-full space-y-4">
      <Button variant="ghost" aria-expanded={open} onClick={() => setOpen(!open)}>
        정책 내용 {open ? '접기' : '보기'}
        <ChevronDownIcon data-icon="inline-end" className={open ? 'rotate-180' : ''} />
      </Button>
      {open &&
        (policy.isPending ? (
          <Skeleton className="h-40 rounded-[16px] bg-muted" />
        ) : !p ? (
          <p className="text-sm text-destructive">정책 내용을 불러오지 못했습니다.</p>
        ) : (
          <div className="space-y-4 rounded-[16px] bg-accent p-5 text-sm">
            <dl className="grid grid-cols-[auto_1fr] gap-x-5 gap-y-1.5">
              <dt className="text-muted-foreground">모집 기간</dt>
              <dd className="font-semibold tabular-nums">{periodText(p.applicationPeriodType, p.applicationStartDate, p.applicationEndDate, p.businessEndDate)}</dd>
              <dt className="text-muted-foreground">대상 지역</dt>
              <dd className="font-semibold">{regionText(p.regionScope, p.regions.map((r) => r.name))}</dd>
            </dl>
            <Block title="정책 소개" text={p.description} />
            <Block title="지원 내용" text={p.supportContent} />
            <Block title="신청 방법" text={p.applicationMethod} />
            <Link to={`/policies/${p.id}`} className="inline-block font-bold text-blue underline underline-offset-4">
              자격 조건·내 판정까지 전체 보기
            </Link>
          </div>
        ))}
    </div>
  )
}
