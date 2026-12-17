import { useEffect, useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { confirmEmail } from '@/api/auth'
import { Button } from '@/components/ui/button'
import { AuthShell } from '@/features/auth/AuthShell'
import { FormAlert } from '@/features/auth/FormBits'
import { ResendVerificationForm } from '@/features/auth/ResendVerificationForm'
import { usePageTitle } from '@/lib/usePageTitle'

export function VerifyEmailPage() {
  usePageTitle('이메일 인증')
  const token = useSearchParams()[0].get('token') ?? ''
  const confirm = useMutation({ mutationFn: confirmEmail })
  const started = useRef(false)

  // 링크는 한 번만 쓸 수 있어서, 개발 모드에서 effect가 두 번 돌아도 요청은 한 번만 보낸다
  useEffect(() => {
    if (token && !started.current) {
      started.current = true
      confirm.mutate(token)
    }
  }, [token, confirm])

  if (confirm.isSuccess) {
    return (
      <AuthShell title="인증이 끝났어요" description={confirm.data.message}>
        <Button asChild className="w-full">
          <Link to="/login">로그인하러 가기</Link>
        </Button>
      </AuthShell>
    )
  }

  if (!token || confirm.isError) {
    return (
      <AuthShell title="인증하지 못했어요" description="새 인증 메일을 받아 다시 시도해 주세요.">
        <FormAlert>{confirm.isError ? confirm.error.message : '링크 주소가 올바르지 않습니다.'}</FormAlert>
        <ResendVerificationForm />
      </AuthShell>
    )
  }

  return (
    <AuthShell title="이메일을 인증하는 중" description="잠시만 기다려 주세요.">
      <div aria-hidden className="h-11 animate-pulse rounded-[14px] bg-muted" />
    </AuthShell>
  )
}
