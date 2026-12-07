import { useState, type FormEvent } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { signup, useAuthStatus } from '@/api/auth'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AuthShell } from '@/features/auth/AuthShell'
import { ConsentNotice } from '@/features/auth/ConsentNotice'
import { Field, FormAlert, PasswordInput, PasswordRules } from '@/features/auth/FormBits'
import { isValidPassword } from '@/features/auth/password'

const CONSENTS = [
  { key: 'termsAgreed', label: '[필수] 이용약관에 동의합니다' },
  { key: 'privacyAgreed', label: '[필수] 개인정보 수집·이용에 동의합니다' },
] as const

export function SignupPage() {
  const navigate = useNavigate()
  const status = useAuthStatus()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [consents, setConsents] = useState({ termsAgreed: false, privacyAgreed: false })

  const submit = useMutation({
    mutationFn: () => signup({ email: email.trim(), password, ...consents }),
    onSuccess: () => navigate('/signup/sent', { state: { email: email.trim() } }),
  })
  const ready = email.trim() !== '' && isValidPassword(password) && consents.termsAgreed && consents.privacyAgreed

  if (status === 'authenticated') return <Navigate to="/" replace />

  const onSubmit = (event: FormEvent) => {
    event.preventDefault()
    if (ready) submit.mutate()
  }

  return (
    <AuthShell
      title="회원가입"
      description="가입 후 메일로 받은 링크를 눌러야 로그인할 수 있어요."
      footer={
        <>
          이미 계정이 있나요?{' '}
          <Link to="/login" className="font-bold text-foreground underline decoration-blue decoration-2 underline-offset-4">
            로그인
          </Link>
        </>
      }
    >
      <form onSubmit={onSubmit} className="space-y-5">
        <Field id="email" label="이메일">
          <Input id="email" type="email" autoComplete="email" required maxLength={320} value={email} onChange={(e) => setEmail(e.target.value)} />
        </Field>
        <Field id="password" label="비밀번호">
          <PasswordInput
            id="password"
            autoComplete="new-password"
            required
            maxLength={20}
            aria-describedby="password-rules"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
          <PasswordRules id="password-rules" value={password} />
        </Field>
        <fieldset className="space-y-3 rounded-[14px] bg-muted/60 p-4">
          <legend className="sr-only">약관 동의</legend>
          {CONSENTS.map((c) => (
            <div key={c.key} className="flex items-center gap-3">
              <Checkbox
                id={c.key}
                checked={consents[c.key]}
                onCheckedChange={(checked) => setConsents((prev) => ({ ...prev, [c.key]: checked === true }))}
                className="size-5 rounded-[6px] border-ink/40 bg-card"
              />
              <Label htmlFor={c.key} className="font-semibold">
                {c.label}
              </Label>
            </div>
          ))}
          <p className="text-sm text-muted-foreground">AI 초안 기능을 쓸 때 일부 정보가 해외 AI 업체(OpenAI)로 전송됩니다.</p>
          <ConsentNotice />
        </fieldset>
        {submit.isError && <FormAlert>{submit.error.message}</FormAlert>}
        <Button type="submit" className="w-full" disabled={!ready || submit.isPending}>
          {submit.isPending ? '가입하는 중' : '가입하기'}
        </Button>
      </form>
    </AuthShell>
  )
}
