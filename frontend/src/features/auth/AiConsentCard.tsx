import { useState } from 'react'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { AI_TRANSFER_TERMS } from './aiTransferTerms'

interface Props {
  title: string
  intro: string
  onAgree: () => void
  pending: boolean
  error: Error | null
}

export function AiConsentCard({ title, intro, onAgree, pending, error }: Props) {
  const [agreed, setAgreed] = useState(false)
  return (
    <div className="raised space-y-4 rounded-[20px] bg-card p-5">
      <h3 className="font-bold">{title}</h3>
      <p className="text-sm text-muted-foreground">{intro}</p>
      <dl className="space-y-2 rounded-[14px] bg-accent px-4 py-3 text-sm">
        {AI_TRANSFER_TERMS.map((item) => (
          <div key={item.term}>
            <dt className="font-bold">{item.term}</dt>
            <dd className="text-muted-foreground">{item.description}</dd>
          </div>
        ))}
      </dl>
      <label className="flex items-center gap-2 text-sm font-semibold">
        <Checkbox checked={agreed} onCheckedChange={(v) => setAgreed(v === true)} />
        [선택] 위 내용으로 개인정보를 국외(OpenAI)로 전송하는 데 동의합니다
      </label>
      <Button type="button" disabled={!agreed || pending} onClick={onAgree}>
        동의하고 계속하기
      </Button>
      {error && <p role="alert" className="text-sm font-semibold text-destructive">{error.message}</p>}
    </div>
  )
}
