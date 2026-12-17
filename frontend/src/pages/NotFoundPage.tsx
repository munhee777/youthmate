import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { usePageTitle } from '@/lib/usePageTitle'

export function NotFoundPage() {
  usePageTitle('페이지를 찾을 수 없어요')
  return (
    <div className="mx-auto max-w-xl space-y-5 py-16 text-center">
      <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">페이지를 찾을 수 없어요</h1>
      <p className="text-muted-foreground">주소가 바뀌었거나 잘못 입력된 것 같아요. 아래에서 다시 찾아보세요.</p>
      <div className="flex justify-center gap-3">
        <Button asChild>
          <Link to="/policies">정책 찾기</Link>
        </Button>
        <Button asChild variant="outline">
          <Link to="/">처음으로</Link>
        </Button>
      </div>
    </div>
  )
}
