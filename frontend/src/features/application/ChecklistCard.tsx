import { useMutation, useQueryClient } from '@tanstack/react-query'
import { setChecklistItem, useChecklist } from '@/api/applications'
import type { ApplicationProgress, Checklist, ChecklistItem } from '@/api/types'
import { ErrorNotice } from '@/components/ErrorNotice'
import { Badge } from '@/components/ui/badge'
import { Checkbox } from '@/components/ui/checkbox'
import { Skeleton } from '@/components/ui/skeleton'
import { decodeEntities } from '@/lib/text'

const GROUPS: { type: ChecklistItem['itemType']; title: string }[] = [
  { type: 'PROCEDURE', title: '신청 절차' },
  { type: 'DOCUMENT', title: '필요 서류' },
]

export function ChecklistCard({ applicationId, editable, status }: { applicationId: number; editable: boolean; status: ApplicationProgress }) {
  const queryClient = useQueryClient()
  const key = ['checklist', applicationId]
  const checklist = useChecklist(applicationId, true)

  // 체크는 바로 보여 주고, 실패하면 이전 상태로 되돌린다
  const toggle = useMutation({
    mutationFn: ({ itemId, done }: { itemId: number; done: boolean }) => setChecklistItem(applicationId, itemId, done),
    onMutate: async ({ itemId, done }) => {
      await queryClient.cancelQueries({ queryKey: key })
      const previous = queryClient.getQueryData<Checklist>(key)
      if (previous) {
        const items = previous.items.map((i) => (i.id === itemId ? { ...i, completedAt: done ? new Date().toISOString() : null } : i))
        queryClient.setQueryData<Checklist>(key, { ...previous, items, completedCount: items.filter((i) => i.completedAt).length })
      }
      return { previous }
    },
    onError: (_e, _v, context) => {
      if (context?.previous) queryClient.setQueryData(key, context.previous)
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: key }),
  })

  if (checklist.isPending) return <Skeleton className="h-48 rounded-[20px] bg-muted" />
  if (checklist.isError) return <ErrorNotice title="체크리스트를 불러오지 못했어요." error={checklist.error} onRetry={() => checklist.refetch()} />

  const { completedCount, totalCount, items } = checklist.data
  if (totalCount === 0) {
    return <p className="rounded-[20px] border border-dashed border-ink/20 p-6 text-center text-muted-foreground">이 정책은 정리된 절차·서류가 없어요. 공식 공고를 확인하세요.</p>
  }

  return (
    <div className="raised space-y-5 rounded-[20px] bg-card p-5 sm:p-6">
      <div className="space-y-2">
        <div className="flex items-baseline justify-between">
          <span className="font-bold">준비 현황</span>
          <span className="text-sm font-bold tabular-nums">
            {completedCount} / {totalCount}
          </span>
        </div>
        <div className="h-2.5 overflow-hidden rounded-full bg-muted" role="progressbar" aria-valuemin={0} aria-valuemax={totalCount} aria-valuenow={completedCount}>
          <div className="h-full rounded-full bg-jade transition-[width] duration-300" style={{ width: `${(completedCount / totalCount) * 100}%` }} />
        </div>
        {!editable && (
          <p className="text-sm text-muted-foreground">
            끝난 신청이라 체크리스트를 바꿀 수 없어요.
            {(status === 'APPROVED' || status === 'REJECTED') && ' 고치려면 위의 결과 정정하기를 먼저 눌러 주세요.'}
          </p>
        )}
      </div>

      {GROUPS.map(({ type, title }) => {
        const group = items.filter((i) => i.itemType === type)
        if (group.length === 0) return null
        return (
          <section key={type} className="space-y-2">
            <h3 className="text-sm font-bold text-muted-foreground">{title}</h3>
            <ul className="divide-y divide-border">
              {group.map((item) => {
                const id = `check-${item.id}`
                return (
                  <li key={item.id} className="flex gap-3 py-3">
                    <Checkbox
                      id={id}
                      checked={!!item.completedAt}
                      disabled={!editable}
                      onCheckedChange={(checked) => toggle.mutate({ itemId: item.id, done: checked === true })}
                      className="mt-0.5 size-5 rounded-[6px] border-ink/40 data-checked:border-jade data-checked:bg-jade"
                    />
                    <label htmlFor={id} className="min-w-0 flex-1 space-y-1">
                      <span className={item.completedAt ? 'font-semibold text-muted-foreground line-through' : 'font-semibold'}>{decodeEntities(item.title)}</span>
                      {item.required && <Badge className="ml-2 bg-pass/50 text-ink">필수</Badge>}
                      {item.description && <p className="text-sm leading-relaxed whitespace-pre-line text-muted-foreground">{decodeEntities(item.description)}</p>}
                    </label>
                  </li>
                )
              })}
            </ul>
          </section>
        )
      })}
      {toggle.isError && <p role="alert" className="text-sm font-semibold text-destructive">{toggle.error.message}</p>}
    </div>
  )
}
