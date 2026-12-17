import { useEffect, useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { confirmEmail } from '@/api/auth'
import { ApiError } from '@/api/client'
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

  // 링크 문제는 서버가 400으로 준다. 네트워크(0)·서버(5xx) 오류는 링크와 무관하니 그대로 알린다
  const linkProblem = !(confirm.error instanceof ApiError) || (confirm.error.status >= 400 && confirm.error.status < 500)
  if (!token || confirm.isError) {
    return (
      <AuthShell title="인증하지 못했어요" description="새 인증 메일을 받아 다시 시도해 주세요.">
        <FormAlert>{confirm.isError ? (linkProblem ? '이미 인증했거나 만료된 링크예요.' : `${confirm.error.message} 잠시 뒤 이 페이지를 새로 고쳐 다시 시도해 주세요.`) : '링크 주소가 올바르지 않아요.'}</FormAlert>
        <p className="text-sm text-muted-foreground">
          이미 인증했다면 바로{' '}
          <Link to="/login" className="font-bold text-foreground underline">
            로그인
          </Link>
          할 수 있어요.
        </p>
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
