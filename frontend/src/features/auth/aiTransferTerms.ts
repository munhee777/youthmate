// AI 초안·AI 검색 사용 전 동의 카드와 개인정보 처리방침이 같은 문구를 쓴다. 바꾸면 application.properties의 youthmate.auth.ai-transfer-version도 올린다
export const AI_TRANSFER_TERMS: { term: string; description: string }[] = [
  { term: '이전받는 자', description: 'OpenAI OpCo, L.L.C. (미국 샌프란시스코). 처리와 저장은 미국 등 해외 서버에서 이뤄질 수 있습니다.' },
  { term: '이용 목적', description: '신청서 초안(지원 동기·자기소개·활용 계획) 작성, AI 검색(입력한 문장과 뜻이 비슷한 정책 찾기)' },
  {
    term: '전송 항목',
    description:
      'AI 초안: 만 나이, 거주 지역, 취업 상태, 학력, 혼인, 개인 소득 구간, 직접 쓴 메모, 해당 정책의 공개 정보. AI 검색: 입력한 검색어. 이름·이메일·생년월일 원본은 보내지 않습니다.',
  },
  { term: '전송 시점', description: '초안 만들기 버튼이나 AI 검색 버튼을 누를 때마다 인터넷으로 전송됩니다.' },
  { term: '보유 기간', description: '공개 문서 기준으로 OpenAI는 오남용 점검용 로그를 최대 30일 보관할 수 있고, API로 보낸 데이터를 모델 학습에 쓰지 않습니다.' },
  { term: '거부 권리', description: '동의하지 않아도 AI 초안·AI 검색 외 모든 기능을 쓸 수 있습니다. 동의 뒤에도 언제든 철회할 수 있습니다.' },
]
