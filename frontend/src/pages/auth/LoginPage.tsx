import { useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { login, resendVerification, useAuthStatus, useMe } from '@/api/auth'
import { ApiError } from '@/api/client'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { AuthShell } from '@/features/auth/AuthShell'
import { Field, FormAlert, PasswordInput } from '@/features/auth/FormBits'
import { usePageTitle } from '@/lib/usePageTitle'

export function LoginPage() {
  usePageTitle('로그인')
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const location = useLocation()
  const requestedFrom = (location.state as { from?: string } | null)?.from
  const from = requestedFrom ?? '/'
  const status = useAuthStatus()
  const me = useMe()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  const submit = useMutation({ mutationFn: () => login(email.trim(), password) })
  const resend = useMutation({
    mutationFn: () => resendVerification(email.trim()),
    onSuccess: () => navigate('/signup/sent', { state: { email: email.trim() } }),
  })
  const notVerified = submit.error instanceof ApiError && submit.error.code === 'EMAIL_NOT_VERIFIED'

  // 로그인에 성공하면 원래 보던 화면으로 돌아가고, 프로필이 없으면 먼저 입력하게 한다
  if (status === 'authenticated' && me.data) {
    return me.data.profileCompleted ? <Navigate to={from} replace /> : <Navigate to="/onboarding" replace state={{ from: requestedFrom }} />
  }

  // 로그인은 됐으니 폼을 다시 보여 주지 않고, 프로필 여부를 알아낼 때까지 기다리거나 다시 시도하게 한다
  if (status === 'authenticated') {
    return (
      <AuthShell title="로그인">
        {me.isError ? (
          <ErrorNotice title="로그인했지만 내 계정을 불러오지 못했어요." error={me.error} onRetry={() => me.refetch()} />
        ) : (
          <p role="status" className="text-muted-foreground">
            내 계정을 불러오는 중이에요.
          </p>
        )}
      </AuthShell>
    )
  }

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    submit.mutate()
  }

  return (
    <AuthShell
      title="로그인"
      footer={
        <>
          아직 계정이 없나요?{' '}
          <Link to="/signup" className="font-bold text-foreground underline decoration-blue decoration-2 underline-offset-4">
            회원가입
          </Link>
        </>
      }
    >
      {requestedFrom && <p className="mb-5 text-sm text-muted-foreground">이 기능은 로그인한 뒤에 쓸 수 있어요.</p>}
      <form onSubmit={onSubmit} className="space-y-5">
        <Field id="email" label="이메일">
          <Input id="email" type="email" autoComplete="email" required maxLength={320} value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field id="password" label="비밀번호">
          <PasswordInput id="password" autoComplete="current-password" required maxLength={100} value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
        {submit.isError && (
          <FormAlert>
            <p>{submit.error.message}</p>
            {notVerified && (
              <Button type="button" variant="outline" className="h-9 px-4" disabled={resend.isPending} onClick={() => !queryClient.isMutating() && resend.mutate()}>
                인증 메일 다시 받기
              </Button>
            )}
            {resend.isError && <p>{resend.error.message}</p>}
          </FormAlert>
        )}
        <Button type="submit" className="w-full" disabled={submit.isPending}>
          {submit.isPending ? '로그인하는 중' : '로그인'}
        </Button>
        <p className="text-center text-sm">
          <Link to="/forgot-password" className="font-semibold text-muted-foreground hover:text-foreground">
            비밀번호를 잊었어요
          </Link>
        </p>
      </form>
    </AuthShell>
  )
}
