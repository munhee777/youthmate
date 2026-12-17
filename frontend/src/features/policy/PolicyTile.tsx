import { Link } from 'react-router'
import type { PolicySummary } from '@/api/types'
import { decodeEntities } from '@/lib/text'
import { CATEGORY, daysLeftText, regionText } from './format'

// 메인 화면 가로 목록용. 첫 번째 분류의 색과 3D 아이콘으로 칠한다
export function PolicyTile({ policy }: { policy: PolicySummary }) {
  const meta = policy.categories[0] ? CATEGORY[policy.categories[0]] : null
  const daysLeft = daysLeftText(policy.applicationStatus, policy.applicationEndDate)
  const sticker =
    daysLeft ??
    (policy.applicationStartDate ? `${policy.applicationStartDate.slice(5).replace('-', '.')} 시작` : null) ??
    (policy.applicationStatus === 'OPEN' && !policy.applicationEndDate ? '상시 모집' : null) ??
    (policy.applicationStatus === 'TO_BE_ANNOUNCED' ? '모집 기간 미정' : null)

  return (
    <Link
      to={`/policies/${policy.id}`}
      style={{ backgroundColor: meta?.tint ?? 'var(--card)' }}
      className="raised pressable relative flex h-56 w-60 shrink-0 snap-start flex-col overflow-hidden rounded-[24px] p-5 outline-none focus-visible:ring-4 focus-visible:ring-ink/40"
    >
      {sticker && (
        <span className="raised-sm w-fit rounded-full bg-card px-3 py-1 text-xs font-extrabold tabular-nums">
          {sticker}
        </span>
      )}
      <h3 className="mt-3 line-clamp-3 text-lg leading-snug font-extrabold tracking-[-0.02em] text-pretty">
        {decodeEntities(policy.title)}
      </h3>
      <p className="mt-auto max-w-[70%] truncate text-sm font-medium text-ink/70">
        {regionText(policy.regionScope, policy.regionNames)}
      </p>
      {meta && (
        <img
          src={meta.icon}
          alt=""
          aria-hidden
          className="pointer-events-none absolute -right-3 -bottom-3 size-24 rotate-[-8deg] drop-shadow-[0_8px_10px_rgb(27_33_66/0.25)]"
        />
      )}
    </Link>
  )
}
