import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { requestPasswordReset } from '@/api/auth'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { AuthShell } from '@/features/auth/AuthShell'
import { Field, FormAlert } from '@/features/auth/FormBits'
import { usePageTitle } from '@/lib/usePageTitle'

export function ForgotPasswordPage() {
  usePageTitle('비밀번호 찾기')
  const [email, setEmail] = useState('')
  const submit = useMutation({ mutationFn: requestPasswordReset })

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    submit.mutate(email.trim())
  }

  return (
    <AuthShell
      title="비밀번호 재설정"
      description="가입한 이메일로 재설정 링크를 보내 드려요. 링크는 30분 동안 쓸 수 있어요."
      footer={
        <Link to="/login" className="font-bold text-foreground underline decoration-blue decoration-2 underline-offset-4">
          로그인으로 돌아가기
        </Link>
      }
    >
      {submit.isSuccess ? (
        <FormAlert tone="success">{submit.data.message}</FormAlert>
      ) : (
        <form onSubmit={onSubmit} className="space-y-5">
          <Field id="email" label="이메일">
            <Input id="email" type="email" autoComplete="email" required maxLength={320} value={email} onChange={(e) => setEmail(e.target.value)} />
          </Field>
          {submit.isError && <FormAlert>{submit.error.message}</FormAlert>}
          <Button type="submit" className="w-full" disabled={submit.isPending}>
            재설정 링크 받기
          </Button>
        </form>
      )}
    </AuthShell>
  )
}
