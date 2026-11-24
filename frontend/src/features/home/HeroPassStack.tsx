import type { PolicySummary } from '@/api/types'
import { ApplicationStatusBadge } from '@/features/policy/ApplicationStatusBadge'
import { CATEGORY, daysLeftText } from '@/features/policy/format'

// 마감이 가까운 실제 정책 세 장을 비스듬히 겹쳐 놓은 패스 카드 더미
const POSES = [
  'translate-x-16 translate-y-24 rotate-[9deg]',
  'translate-x-8 translate-y-12 rotate-[2deg]',
  '-translate-x-2 -translate-y-1 rotate-[-6deg]',
]

export function HeroPassStack({ policies }: { policies: PolicySummary[] }) {
  const cards = policies.slice(0, 3).reverse()
  return (
    <div aria-hidden className="relative h-72 w-full max-w-sm [perspective:1200px] sm:h-80">
      <div className="absolute inset-0 [transform:rotateX(14deg)_rotateY(-16deg)] [transform-style:preserve-3d]">
        {cards.map((p, i) => {
          const meta = p.categories[0] ? CATEGORY[p.categories[0]] : null
          const front = i === cards.length - 1
          return (
            <div
              key={p.id}
              style={{ backgroundColor: front ? 'var(--card)' : (meta?.tint ?? 'var(--card)') }}
              className={`raised absolute top-0 left-2 w-64 rounded-[22px] p-4 text-ink sm:w-72 ${POSES[i + 3 - cards.length]}`}
            >
              <div className="flex items-center gap-2">
                <ApplicationStatusBadge status={p.applicationStatus} />
                <span className="text-xs font-bold text-jade tabular-nums">
                  {daysLeftText(p.applicationStatus, p.applicationEndDate)}
                </span>
              </div>
              <p className="mt-2 line-clamp-2 font-extrabold leading-snug tracking-[-0.02em]">{p.title}</p>
              <div className="mt-3 flex items-center justify-between border-t border-dashed border-ink/20 pt-3">
                <span className="truncate text-xs text-ink/60">{p.agencyName}</span>
                {meta && <img src={meta.icon} alt="" className="size-9" />}
              </div>
            </div>
          )
        })}
      </div>
      <img
        src="/icons/3d/money_bag.png"
        alt=""
        className="absolute -top-4 right-0 size-20 rotate-12 drop-shadow-[0_14px_14px_rgb(0_0_0/0.35)] sm:size-24"
      />
      <img
        src="/icons/3d/admission_tickets.png"
        alt=""
        className="absolute bottom-0 -left-4 size-16 -rotate-12 drop-shadow-[0_14px_14px_rgb(0_0_0/0.35)] sm:size-20"
      />
    </div>
  )
}
