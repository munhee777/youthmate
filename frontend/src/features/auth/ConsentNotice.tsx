import { Link } from 'react-router'

// 가입 화면의 개인정보 수집·이용 안내. 문구를 바꾸면 application.properties의 youthmate.auth.privacy-version도 올린다
const ITEMS: { term: string; description: string }[] = [
  {
    term: '수집 항목',
    description: '이메일, 비밀번호(암호화 저장), 생년월일, 거주 지역(시·군·구), 취업 상태. 입력하면 학력, 혼인, 성별, 소득, 가구 정보도 저장합니다.',
  },
  { term: '이용 목적', description: '가입·로그인, 청년 정책 자격 판정, 신청 진행 관리, AI 신청서 초안 작성' },
  { term: '보유 기간', description: '탈퇴하면 바로 삭제하며, 백업에서는 최대 7일 안에 사라집니다.' },
  {
    term: '해외 전송(AI 초안)',
    description:
      '초안 생성 버튼을 누를 때만 만 나이, 거주 지역, 취업 상태, 학력, 혼인, 개인 소득 구간, 직접 쓴 메모가 AI 제공업체 OpenAI로 전송됩니다. 이름·이메일·생년월일 원본은 보내지 않습니다.',
  },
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
      <Link to="/privacy" target="_blank" className="mt-3 inline-block font-bold underline underline-offset-4">
        개인정보 처리방침 전문 보기
      </Link>
    </details>
  )
}
