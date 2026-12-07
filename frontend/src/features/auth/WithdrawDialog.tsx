import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { withdraw } from '@/api/auth'
import { Button } from '@/components/ui/button'
import {
  AlertDialog,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
import { Field, FormAlert, PasswordInput } from './FormBits'

export function WithdrawDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (open: boolean) => void }) {
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)
  const queryClient = useQueryClient()
  const navigate = useNavigate()

  const close = (next: boolean) => {
    if (pending) return
    if (!next) {
      setPassword('')
      setError(null)
    }
    onOpenChange(next)
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    setPending(true)
    setError(null)
    try {
      await withdraw(password)
      // 이전 사용자 정보가 화면에 남지 않게 캐시를 모두 지운다
      queryClient.clear()
      navigate('/')
    } catch (e) {
      setError(e instanceof Error ? e.message : '탈퇴하지 못했습니다.')
      setPending(false)
    }
  }

  return (
    <AlertDialog open={open} onOpenChange={close}>
      <AlertDialogContent>
        <form onSubmit={submit} className="space-y-4">
          <AlertDialogHeader>
            <AlertDialogTitle>회원 탈퇴</AlertDialogTitle>
            <AlertDialogDescription>
              프로필, 판정 결과, 신청 기록, 초안, 관심 정책, 동의 이력이 바로 삭제되고 되돌릴 수 없습니다. 백업에서는 최대 7일 안에 사라집니다.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <Field id="withdraw-password" label="비밀번호 확인">
            <PasswordInput
              id="withdraw-password"
              autoComplete="current-password"
              required
              maxLength={100}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </Field>
          {error && <FormAlert>{error}</FormAlert>}
          <AlertDialogFooter>
            <AlertDialogCancel disabled={pending}>취소</AlertDialogCancel>
            <Button type="submit" variant="destructive" disabled={pending || !password}>
              {pending ? '탈퇴하는 중…' : '탈퇴하기'}
            </Button>
          </AlertDialogFooter>
        </form>
      </AlertDialogContent>
    </AlertDialog>
  )
}
