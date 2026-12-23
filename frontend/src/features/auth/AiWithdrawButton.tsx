import { useWithdrawAiTransfer } from '@/api/policies'
import { ConfirmButton } from '@/features/application/ConfirmButton'

export function AiWithdrawButton() {
  const withdraw = useWithdrawAiTransfer()
  return (
    <div className="text-right">
      <ConfirmButton
        needConfirm
        title="AI 전송 동의를 철회할까요?"
        description="철회하면 다시 동의하기 전까지 AI 검색을 쓰거나 AI 초안을 만들 수 없어요. 이미 만든 초안은 그대로 남아요."
        confirmLabel="철회"
        onConfirm={() => withdraw.mutate()}
        disabled={withdraw.isPending}
        variant="ghost"
        className="h-8 px-2 text-xs text-muted-foreground"
      >
        AI 전송 동의 철회
      </ConfirmButton>
      {withdraw.isError && (
        <p role="alert" className="text-sm font-semibold text-destructive">
          {withdraw.error.message}
        </p>
      )}
    </div>
  )
}
