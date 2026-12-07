// 문의 메일은 전용 주소를 만든 뒤 여기만 바꾼다
const CONTACT_EMAIL = '(전용 메일 준비 중)'
const EFFECTIVE_DATE = '2026-12-07'

const SECTIONS: { title: string; body: string[] }[] = [
  {
    title: '1. 수집하는 항목',
    body: [
      '가입할 때: 이메일, 비밀번호(암호화해 저장하며 원문은 보관하지 않습니다)',
      '프로필을 입력할 때: 생년월일, 거주 지역(시·군·구), 취업 상태. 입력하면 학력, 혼인, 성별, 소득, 가구 정보도 저장합니다.',
      '서비스를 쓰면서: 저장한 정책, 신청 진행 기록, 자격 판정 결과, AI 초안 생성 횟수',
    ],
  },
  {
    title: '2. 이용 목적',
    body: ['가입·로그인, 청년 정책 자격 판정, 신청 진행 관리, AI 신청서 초안 작성, 서비스 오남용 방지(요청 횟수 제한)'],
  },
  {
    title: '3. 보유 기간과 삭제',
    body: [
      '회원 탈퇴 시 계정과 입력한 정보, 동의 이력을 바로 삭제합니다.',
      '백업에는 최대 7일, 서버 로그에는 최대 30일 남을 수 있고 그 뒤 사라집니다.',
    ],
  },
  {
    title: '4. 해외 전송(AI 초안)',
    body: [
      'AI 초안 생성 버튼을 누를 때만 만 나이, 거주 지역, 취업 상태, 학력, 혼인, 개인 소득 구간, 직접 쓴 메모가 AI 제공업체 OpenAI로 전송됩니다. 이름, 이메일, 생년월일 원본은 보내지 않습니다.',
      'OpenAI의 공개 문서 기준으로 API로 보낸 데이터는 기본적으로 모델 학습에 쓰이지 않으며, 오남용 점검용 로그에 최대 30일 보관될 수 있습니다.',
    ],
  },
  {
    title: '5. 동의 거부와 권리',
    body: [
      '동의하지 않을 수 있으나 필수 항목이라 가입은 할 수 없습니다. AI 초안은 쓰지 않아도 다른 기능은 이용할 수 있습니다.',
      '입력한 정보는 서비스 화면에서 보고 고칠 수 있고, 회원 탈퇴로 삭제할 수 있습니다. 그 외 요청은 아래 주소로 문의해 주세요.',
    ],
  },
  {
    title: '6. 안전 조치',
    body: ['저장소 암호화와 HTTPS 전송 암호화를 적용하고, 비밀번호와 인증 토큰은 해시로 저장합니다.'],
  },
  { title: '7. 문의', body: [`개인정보 관련 문의: ${CONTACT_EMAIL}`] },
]

export function PrivacyPage() {
  return (
    <article className="mx-auto max-w-2xl space-y-6 px-4 py-10">
      <header>
        <h1 className="text-2xl font-bold">개인정보 처리방침</h1>
        <p className="mt-1 text-sm text-muted-foreground">시행일 {EFFECTIVE_DATE}</p>
      </header>
      {SECTIONS.map((section) => (
        <section key={section.title} className="space-y-2">
          <h2 className="font-bold">{section.title}</h2>
          {section.body.map((text) => (
            <p key={text} className="text-sm text-muted-foreground">{text}</p>
          ))}
        </section>
      ))}
    </article>
  )
}
