import { Button } from '@/components/ui/button'
import { safeUrl } from './format'

interface Props {
  applicationUrl: string | null
  siteUrl: string | null
  noticeUrl: string | null
}

// 신청 화면 주소가 있으면 그 주소만, 없으면 공고·안내 화면과 신청 사이트 홈을 구분해 보여 준다
export function ApplyLinks({ applicationUrl, siteUrl, noticeUrl }: Props) {
  const apply = safeUrl(applicationUrl)
  if (apply) return <LinkButton href={apply} label="공식 신청 페이지 열기" />
  const notice = safeUrl(noticeUrl)
  const site = safeUrl(siteUrl)
  const fromYouthCenter = notice?.startsWith('https://www.youthcenter.go.kr/') ?? false
  return (
    <>
      {notice && <LinkButton href={notice} label={fromYouthCenter ? '온통청년에서 원문 보기' : '공고·신청 안내 보기'} />}
      {site && <LinkButton href={site} label="신청 사이트 홈 열기" outline={notice !== null} />}
      <p className="order-last w-full text-xs text-muted-foreground">
        바로 신청하는 화면 주소가 등록되지 않은 정책이에요.{' '}
        {site ? '신청 사이트에서 정책 이름으로 찾아 주세요.' : '신청 방법과 담당 기관을 확인해 주세요.'}
      </p>
    </>
  )
}

function LinkButton({ href, label, outline = false }: { href: string; label: string; outline?: boolean }) {
  return (
    <Button asChild variant={outline ? 'outline' : 'default'} className="w-full sm:w-auto">
      <a href={href} target="_blank" rel="noopener noreferrer">
        {label}
      </a>
    </Button>
  )
}
