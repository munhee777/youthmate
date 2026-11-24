import { Button } from '@/components/ui/button'

export function Pager({ page, totalPages, onChange }: { page: number; totalPages: number; onChange: (page: number) => void }) {
  if (totalPages <= 1) return null
  return (
    <nav className="flex items-center justify-center gap-4 pt-2" aria-label="페이지">
      <Button variant="outline" disabled={page === 0} onClick={() => onChange(page - 1)}>
        이전
      </Button>
      <span className="text-sm tabular-nums">
        {page + 1} / {totalPages}
      </span>
      <Button variant="outline" disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
        다음
      </Button>
    </nav>
  )
}
