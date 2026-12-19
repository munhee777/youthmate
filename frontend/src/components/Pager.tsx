import { Button } from '@/components/ui/button'

const BLOCK_SIZE = 7

// 번호를 7개씩 묶어 보여 주고, 이전·다음은 앞뒤 묶음으로 넘긴다
export function Pager({ page, totalPages, onChange }: { page: number; totalPages: number; onChange: (page: number) => void }) {
  if (totalPages <= 1 && page === 0) return null
  const current = page + 1
  // 주소에 범위를 넘는 쪽이 들어와도 마지막 묶음을 보여 준다
  const shown = Math.min(current, totalPages)
  const first = shown - ((shown - 1) % BLOCK_SIZE)
  const last = Math.min(first + BLOCK_SIZE - 1, totalPages)
  return (
    <nav className="flex items-center justify-center pt-2 sm:gap-1" aria-label="페이지">
      {first > 1 && (
        <Button variant="ghost" aria-label={`이전 번호 묶음, ${first - 1}쪽으로`} onClick={() => onChange(first - 2)} className="px-2 sm:px-4">
          이전
        </Button>
      )}
      {Array.from({ length: last - first + 1 }, (_, i) => first + i).map((n) => (
        <Button
          key={n}
          variant={n === current ? 'default' : 'ghost'}
          aria-label={`${n}쪽`}
          aria-current={n === current ? 'page' : undefined}
          onClick={() => n !== current && onChange(n - 1)}
          className="max-w-11 min-w-0 flex-1 px-0 tabular-nums"
        >
          {n}
        </Button>
      ))}
      {last < totalPages && (
        <Button variant="ghost" aria-label={`다음 번호 묶음, ${last + 1}쪽으로`} onClick={() => onChange(last)} className="px-2 sm:px-4">
          다음
        </Button>
      )}
    </nav>
  )
}
