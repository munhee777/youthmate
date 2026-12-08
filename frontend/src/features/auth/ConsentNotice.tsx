import { Link } from 'react-router'

// 가입 화면의 개인정보 수집·이용 안내. 문구를 바꾸면 application.properties의 youthmate.auth.privacy-version도 올린다
const ITEMS: { term: string; description: string }[] = [
  {
    term: '수집 항목',
    description: '이메일, 비밀번호(암호화 저장), 생년월일, 거주 지역(시·군·구), 취업 상태. 입력하면 학력, 혼인, 성별, 중소기업 재직·군 복무 여부, 소득, 가구 정보, 확인 필요 조건에 대한 본인 답변(선택)도 저장합니다.',
  },
  { term: '이용 목적', description: '가입·로그인, 청년 정책 자격 판정, 신청 진행 관리, AI 신청서 초안 작성' },
  { term: '보유 기간', description: '탈퇴하면 바로 삭제하며, 백업에서는 최대 7일 안에 사라집니다.' },
  { term: 'AI 초안', description: 'AI 초안은 사용하기 전에 해외 전송 동의를 따로 받으며, 동의하지 않아도 가입할 수 있습니다.' },
  { term: '동의 거부', description: '동의하지 않을 수 있지만, 필수 항목이라 가입할 수 없습니다.' },
]

export function ConsentNotice() {
  return (
    <details className="rounded-[10px] bg-card px-4 py-3 text-sm">
      <summary className="cursor-pointer font-bold">개인정보 수집·이용 내용 보기</summary>
      <dl className="mt-3 space-y-2">
        {ITEMS.map((item) => (
          <div key={item.term}>
            <dt className="font-bold">{item.term}</dt>
            <dd className="text-muted-foreground">{item.description}</dd>
          </div>
        ))}
      </dl>
      <div className="mt-3 flex gap-4 font-bold">
        <Link to="/terms" target="_blank" className="underline underline-offset-4">
          이용약관 보기
        </Link>
        <Link to="/privacy" target="_blank" className="underline underline-offset-4">
          개인정보 처리방침 보기
        </Link>
      </div>
    </details>
  )
}
