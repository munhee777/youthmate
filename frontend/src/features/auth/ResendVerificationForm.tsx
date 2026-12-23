import { useEffect, useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { resendVerification } from '@/api/auth'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Field, FormAlert } from './FormBits'

const COOLDOWN_SECONDS = 60

export function ResendVerificationForm({ initialEmail = '' }: { initialEmail?: string }) {
  const queryClient = useQueryClient()
  const [email, setEmail] = useState(initialEmail)
  const [cooldown, setCooldown] = useState(0)
  const resend = useMutation({ mutationFn: resendVerification, onSuccess: () => setCooldown(COOLDOWN_SECONDS) })

  useEffect(() => {
    if (cooldown <= 0) return
    const timer = setTimeout(() => setCooldown((s) => s - 1), 1000)
    return () => clearTimeout(timer)
  }, [cooldown])

  const submit = (event: FormEvent) => {
    event.preventDefault()
    // 버튼이 꺼지기 전의 두 번째 클릭이 메일을 또 보내 첫 링크를 무효로 만들지 않게 한다
    if (!queryClient.isMutating()) resend.mutate(email.trim())
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <Field id="resend-email" label="이메일">
        <Input id="resend-email" type="email" autoComplete="email" required maxLength={320} value={email} onChange={(e) => setEmail(e.target.value)} />
      </Field>
      {resend.isSuccess && <FormAlert tone="success">{resend.data.message}</FormAlert>}
      {resend.isError && <FormAlert>{resend.error.message}</FormAlert>}
      <Button type="submit" variant="outline" className="w-full" disabled={resend.isPending || cooldown > 0}>
        {cooldown > 0 ? `${cooldown}초 후 다시 보낼 수 있어요` : '인증 메일 다시 받기'}
      </Button>
    </form>
  )
}
