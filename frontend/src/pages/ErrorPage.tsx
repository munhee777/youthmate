import { Button } from '@/components/ui/button'
import { usePageTitle } from '@/lib/usePageTitle'

// 새로 배포하면 열려 있던 탭이 찾는 이전 화면 파일이 없어진다. 새로고침하면 새 파일로 다시 연다
export function ErrorPage() {
  usePageTitle('화면을 열지 못했어요')
  return (
    <div role="alert" className="mx-auto max-w-xl space-y-5 px-4 py-16 text-center">
      <h1 className="text-[clamp(1.75rem,4.5vw,2.4rem)] leading-[1.15] font-black tracking-[-0.04em]">화면을 열지 못했어요</h1>
      <p className="text-muted-foreground">서비스가 업데이트됐거나 연결이 잠시 끊겼을 수 있어요. 새로고침하면 대부분 해결돼요.</p>
      <Button type="button" onClick={() => window.location.reload()}>
        새로고침
      </Button>
    </div>
  )
}
