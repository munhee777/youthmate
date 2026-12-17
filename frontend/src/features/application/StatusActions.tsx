import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { changeApplicationStatus } from '@/api/applications'
import type { ApplicationProgress, ApplicationRow } from '@/api/types'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { ConfirmButton } from './ConfirmButton'
import { nextActions } from './progress'

const today = () => new Date().toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' })

// 오늘을 고르면 지금 시각, 지난 날짜면 그날 정오로 보낸다(서버는 미래 시각을 거절)
function toSubmittedAt(date: string) {
  return date === today() ? new Date().toISOString() : `${date}T12:00:00+09:00`
}

export function StatusActions({ application }: { application: ApplicationRow }) {
  const queryClient = useQueryClient()
  const [submitting, setSubmitting] = useState(false)
  const [date, setDate] = useState(
    application.submittedAt ? new Date(application.submittedAt).toLocaleDateString('sv-SE', { timeZone: 'Asia/Seoul' }) : today(),
  )

  const change = useMutation({
    mutationFn: ({ to, submittedAt }: { to: ApplicationProgress; submittedAt?: string }) =>
      changeApplicationStatus(application.id, to, submittedAt),
    onSuccess: (detail) => {
      setSubmitting(false)
      queryClient.setQueryData(['application', application.id], detail)
      queryClient.invalidateQueries({ queryKey: ['applications'] })
      queryClient.invalidateQueries({ queryKey: ['activity', application.policyId] })
    },
  })

  const actions = nextActions(application.status)
  if (actions.length === 0) return null

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap gap-2">
        {actions.map(({ to, label }) => {
          if (to === 'SUBMITTED') {
            return (
              <Button key={to} onClick={() => setSubmitting(true)} disabled={change.isPending}>
                {label}
              </Button>
            )
          }
          if (to === 'WITHDRAWN') {
            return (
              <AlertDialog key={to}>
                <AlertDialogTrigger asChild>
                  <Button variant="outline" disabled={change.isPending} className="text-destructive">
                    {label}
                  </Button>
                </AlertDialogTrigger>
                <AlertDialogContent>
                  <AlertDialogHeader>
                    <AlertDialogTitle>이 신청을 그만둘까요?</AlertDialogTitle>
                    <AlertDialogDescription>
                      그만둔 신청은 되돌릴 수 없어요. 다시 하려면 정책 상세에서 새로 신청 준비를 시작하면 돼요.
                    </AlertDialogDescription>
                  </AlertDialogHeader>
                  <AlertDialogFooter>
                    <AlertDialogCancel>취소</AlertDialogCancel>
                    <AlertDialogAction onClick={() => change.mutate({ to })} className="bg-destructive shadow-none hover:bg-destructive/90">
                      그만두기
                    </AlertDialogAction>
                  </AlertDialogFooter>
                </AlertDialogContent>
              </AlertDialog>
            )
          }
          if (to === 'PREPARING' && application.status === 'SUBMITTED') {
            return (
              <ConfirmButton
                key={to}
                needConfirm
                variant="outline"
                disabled={change.isPending}
                title="제출 전으로 되돌릴까요?"
                description="제출 전으로 되돌리면 기록한 제출일이 지워져요."
                confirmLabel="되돌리기"
                onConfirm={() => change.mutate({ to })}
              >
                {label}
              </ConfirmButton>
            )
          }
          return (
            <Button key={to} variant="outline" onClick={() => change.mutate({ to })} disabled={change.isPending}>
              {label}
            </Button>
          )
        })}
      </div>

      {submitting && (
        <form
          className="flex flex-wrap items-end gap-3 rounded-[16px] bg-accent p-4"
          onSubmit={(e) => {
            e.preventDefault()
            change.mutate({ to: 'SUBMITTED', submittedAt: toSubmittedAt(date) })
          }}
        >
          <label className="space-y-1.5">
            <span className="block text-sm font-bold">언제 제출했나요?</span>
            <Input type="date" value={date} max={today()} onChange={(e) => setDate(e.target.value)} className="w-44" required />
          </label>
          <Button type="submit" disabled={change.isPending || !date}>
            제출함으로 기록
          </Button>
          {(application.status === 'APPROVED' || application.status === 'REJECTED') && (
            <>
              <Button type="button" variant="outline" disabled={change.isPending} onClick={() => change.mutate({ to: 'PREPARING' })}>
                제출하지 않음
              </Button>
              <p className="basis-full text-sm text-muted-foreground">'제출하지 않음'을 고르면 기록한 제출일이 지워져요.</p>
            </>
          )}
          <Button type="button" variant="ghost" onClick={() => setSubmitting(false)}>
            취소
          </Button>
        </form>
      )}

      {change.isError && <p className="text-sm font-semibold text-destructive">{change.error.message}</p>}
    </div>
  )
}
