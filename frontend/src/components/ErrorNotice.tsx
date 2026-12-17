import { Button } from '@/components/ui/button'

// 불러오기에 실패했을 때 무엇이 안 됐는지와 다시 시도할 방법을 함께 보여 준다. title은 "정책을 불러오지 못했어요."처럼 문장 전체를 받는다
export function ErrorNotice({ title, error, onRetry }: { title: string; error?: Error | null; onRetry: () => void }) {
  return (
    <div role="alert" className="space-y-3 rounded-[16px] bg-muted/60 px-5 py-4">
      <p className="font-semibold">{title}</p>
      {error?.message && <p className="text-sm text-muted-foreground">{error.message}</p>}
      <Button type="button" variant="outline" className="h-9 px-4" onClick={onRetry}>
        다시 시도
      </Button>
    </div>
  )
}
