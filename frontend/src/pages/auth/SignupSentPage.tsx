import { Link, useLocation } from 'react-router'
import { AuthShell } from '@/features/auth/AuthShell'
import { ResendVerificationForm } from '@/features/auth/ResendVerificationForm'
import { usePageTitle } from '@/lib/usePageTitle'

export function SignupSentPage() {
  usePageTitle('인증 메일 발송')
  const email = (useLocation().state as { email?: string } | null)?.email

  return (
    <AuthShell
      title="메일함을 확인하세요"
      description={
        <>
          {email ? <strong className="text-foreground">{email}</strong> : '입력한 이메일'}로 인증 링크를 보냈어요. 링크는 24시간 동안
          쓸 수 있어요. 메일이 안 보이면 스팸함도 확인해 보세요.
        </>
      }
      footer={
        <Link to="/login" className="font-bold text-foreground underline decoration-blue decoration-2 underline-offset-4">
          로그인으로 돌아가기
        </Link>
      }
    >
      <ResendVerificationForm initialEmail={email} />
    </AuthShell>
  )
}
