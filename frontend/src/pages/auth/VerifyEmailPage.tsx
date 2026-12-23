import { useEffect, useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { confirmEmail } from '@/api/auth'
import { ApiError } from '@/api/client'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { AuthShell } from '@/features/auth/AuthShell'
import { FormAlert } from '@/features/auth/FormBits'
import { ResendVerificationForm } from '@/features/auth/ResendVerificationForm'
import { usePageTitle } from '@/lib/usePageTitle'

const LINK_ERRORS = ['INVALID_INPUT', 'INVALID_EMAIL_TOKEN', 'EXPIRED_EMAIL_TOKEN']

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

  // 요청 제한·네트워크·서버 오류는 링크와 무관하니 같은 링크로 다시 시도하게 한다
  const linkBroken = !token || (confirm.error instanceof ApiError && LINK_ERRORS.includes(confirm.error.code ?? ''))
  if (confirm.isError && !linkBroken) {
    return (
      <AuthShell title="인증하지 못했어요">
        <ErrorNotice title="이메일 인증을 마치지 못했어요." error={confirm.error} onRetry={() => confirm.mutate(token)} />
      </AuthShell>
    )
  }
  if (linkBroken) {
    return (
      <AuthShell title="인증하지 못했어요" description="새 인증 메일을 받아 다시 시도해 주세요.">
        <FormAlert>{confirm.isError ? '이미 인증했거나 만료된 링크예요.' : '링크 주소가 올바르지 않아요.'}</FormAlert>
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
