import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { confirmPasswordReset } from '@/api/auth'
import { ApiError } from '@/api/client'
import { Button } from '@/components/ui/button'
import { AuthShell } from '@/features/auth/AuthShell'
import { Field, FormAlert, PasswordInput, PasswordRules } from '@/features/auth/FormBits'
import { isValidPassword } from '@/features/auth/password'
import { usePageTitle } from '@/lib/usePageTitle'

const LINK_ERRORS = ['INVALID_EMAIL_TOKEN', 'EXPIRED_EMAIL_TOKEN']

export function ResetPasswordPage() {
  usePageTitle('비밀번호 재설정')
  const token = useSearchParams()[0].get('token') ?? ''
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const submit = useMutation({ mutationFn: () => confirmPasswordReset(token, password) })

  const mismatch = confirm !== '' && confirm !== password
  const ready = isValidPassword(password) && confirm === password
  const linkBroken = !token || (submit.error instanceof ApiError && LINK_ERRORS.includes(submit.error.code ?? ''))

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    if (ready) submit.mutate()
  }

  if (submit.isSuccess) {
    return (
      <AuthShell title="비밀번호를 바꿨어요" description={submit.data.message}>
        <Button asChild className="w-full">
          <Link to="/login">로그인하러 가기</Link>
        </Button>
      </AuthShell>
    )
  }

  if (linkBroken) {
    return (
      <AuthShell title="링크를 쓸 수 없어요">
        <FormAlert>{submit.isError ? submit.error.message : '링크 주소가 올바르지 않습니다.'}</FormAlert>
        <Button asChild variant="outline" className="w-full">
          <Link to="/forgot-password">재설정 메일 다시 받기</Link>
        </Button>
      </AuthShell>
    )
  }

  return (
    <AuthShell title="새 비밀번호 설정" description="앞으로 로그인할 때 쓸 비밀번호를 입력하세요.">
      <form onSubmit={onSubmit} className="space-y-5">
        <Field id="new-password" label="새 비밀번호">
          <PasswordInput
            id="new-password"
            autoComplete="new-password"
            required
            maxLength={20}
            aria-describedby="password-rules"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          <PasswordRules id="password-rules" value={password} />
        </Field>
        <Field id="confirm-password" label="새 비밀번호 확인">
          <PasswordInput
            id="confirm-password"
            autoComplete="new-password"
            required
            maxLength={20}
            aria-invalid={mismatch}
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
          />
          {mismatch && <p className="text-sm font-semibold text-destructive">비밀번호가 서로 달라요.</p>}
        </Field>
        {submit.isError && <FormAlert>{submit.error.message}</FormAlert>}
        <Button type="submit" className="w-full" disabled={!ready || submit.isPending}>
          비밀번호 바꾸기
        </Button>
      </form>
    </AuthShell>
  )
}
