import { Link } from 'react-router'
import { useCategoryCounts } from '@/api/policies'
import { CATEGORY, CATEGORY_ORDER } from '@/features/policy/format'

export function CategoryShelf() {
  const counts = useCategoryCounts()
  const countOf = (code: string) => counts.data?.find((c) => c.category === code)?.count

  return (
    <nav aria-label="분야별 정책" className="-mx-4 flex gap-3 overflow-x-auto px-4 pt-1 pb-3 [scrollbar-width:none] sm:mx-0 sm:grid sm:grid-cols-5 sm:gap-4 sm:overflow-visible sm:px-0">
      {CATEGORY_ORDER.map((code) => {
        const meta = CATEGORY[code]
        const count = countOf(code)
        return (
          <Link
            key={code}
            to={`/policies?category=${code}`}
            className="raised-sm pressable group flex w-28 shrink-0 flex-col items-center sm:w-auto gap-1 rounded-[20px] bg-card px-2 pt-3 pb-3 outline-none hover:bg-accent focus-visible:ring-4 focus-visible:ring-pass"
          >
            <span className="grid size-16 place-items-center rounded-full" style={{ backgroundColor: meta.tint }}>
              <img src={meta.icon} alt="" className="size-12 transition-transform group-hover:-translate-y-0.5 group-hover:rotate-[-6deg]" />
            </span>
            <span className="mt-1 text-sm font-extrabold">{meta.label}</span>
            <span className="text-xs text-muted-foreground tabular-nums">
              {count != null ? `${count.toLocaleString('ko-KR')}개` : ' '}
            </span>
          </Link>
        )
      })}
    </nav>
  )
}
