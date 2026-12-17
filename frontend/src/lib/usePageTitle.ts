import { useEffect } from 'react'

// 브라우저 탭과 방문 기록에서 화면을 구분할 수 있게 한다
export function usePageTitle(title?: string) {
  useEffect(() => {
    document.title = title ? `${title} | 청년핏` : '청년핏'
  }, [title])
}
