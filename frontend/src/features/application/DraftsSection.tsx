import { useEffect, useState, type FormEvent } from 'react'
import { Link, useLocation } from 'react-router'
import { CopyIcon, LoaderCircleIcon, SparklesIcon, Trash2Icon } from 'lucide-react'
import { cn } from 'cn'
import { useDraftActions, useDrafts } from '@/api/drafts'
import type { DraftItem, Drafts } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { AI_TRANSFER_TERMS } from '@/features/auth/aiTransferTerms'
import { ConfirmButton } from './ConfirmButton'

const NOTE_MAX = 500
const textarea =
  'w-full rounded-[14px] border border-input bg-card px-4 py-3 text-[0.95rem] leading-relaxed outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/30 disabled:bg-muted/50'

type Actions = ReturnType<typeof useDraftActions>

function ErrorText({ error }: { error: Error | null }) {
  return error ? <p className="text-sm font-semibold text-destructive">{error.message}</p> : null
}

// 서버는 응답이 없으면 30초씩 두 번 시도하고 포기한다. 초는 매번 읽히지 않게 화면에만 보인다
function GeneratingNotice() {
  const [seconds, setSeconds] = useState(0)
  useEffect(() => {
    const timer = setInterval(() => setSeconds((s) => s + 1), 1000)
    return () => clearInterval(timer)
  }, [])
  return (
    <div className="flex items-center gap-3 rounded-[14px] bg-accent px-4 py-3 text-sm">
      <LoaderCircleIcon aria-hidden className="size-4 shrink-0 animate-spin motion-reduce:animate-none" />
      <p role="status" className="mr-auto font-semibold">
        AI가 초안을 쓰고 있어요. 응답이 늦으면 1분쯤 걸릴 수 있어요.
      </p>
      <span aria-hidden className="text-muted-foreground tabular-nums">
        {seconds}초
      </span>
    </div>
  )
}

function DraftCard({ item, editable, aiConsent, actions }: { item: DraftItem; editable: boolean; aiConsent: boolean; actions: Actions }) {
  const [text, setText] = useState(item.answer)
  const [copied, setCopied] = useState(false)
  const dirty = text !== item.answer
  const edited = item.aiDraft != null && item.answer !== item.aiDraft
  const over = item.charLimit != null && text.length > item.charLimit
  const generating = actions.generateOne.isPending && actions.generateOne.variables === item.id
  // 새 초안이 덮어쓸 문항은 생성 중에 고치지 못하게 한다
  const replacing = generating || (actions.generateCommon.isPending && item.questionType !== 'CUSTOM')
  // 생성 상태를 하나씩만 추적하므로 끝나기 전에는 다른 생성을 시작하지 않는다
  const anyGenerating = actions.generateOne.isPending || actions.generateCommon.isPending

  const copy = async () => {
    await navigator.clipboard.writeText(text)
    setCopied(true)
    setTimeout(() => setCopied(false), 1500)
  }

  return (
    <li className="raised space-y-3 rounded-[20px] bg-card p-5">
      <div className="flex flex-wrap items-start gap-2">
        <h3 className="flex-1 font-bold leading-snug whitespace-pre-line">{item.question}</h3>
        {item.questionType === 'CUSTOM' && <Badge className="bg-sky text-ink">내 공고 문항</Badge>}
      </div>

      {item.aiDraft == null && item.answer === '' ? (
        <p className="rounded-[14px] bg-muted/60 px-4 py-6 text-center text-sm text-muted-foreground">아직 초안이 없어요.</p>
      ) : (
        <textarea
          aria-label={`${item.question} 답변`}
          value={text}
          onChange={(e) => setText(e.target.value)}
          disabled={!editable || replacing}
          rows={8}
          maxLength={5000}
          className={textarea}
        />
      )}

      {generating && <GeneratingNotice />}

      <div className="flex flex-wrap items-center gap-2">
        <span className={cn('mr-auto text-xs font-semibold tabular-nums', over ? 'text-destructive' : 'text-muted-foreground')}>
          {text.length.toLocaleString('ko-KR')}자{item.charLimit != null && ` / ${item.charLimit.toLocaleString('ko-KR')}자`}
          {edited && !dirty && ' (직접 고침)'}
        </span>
        {text !== '' && (
          <Button type="button" variant="ghost" className="h-9 px-3" onClick={copy}>
            <CopyIcon data-icon="inline-start" />
            {copied ? '복사됨' : '복사'}
          </Button>
        )}
        {editable && dirty && (
          <Button type="button" className="h-9 px-4" disabled={actions.saveAnswer.isPending} onClick={() => actions.saveAnswer.mutate({ draftId: item.id, answer: text })}>
            저장
          </Button>
        )}
        {editable && aiConsent && (
          <ConfirmButton
            needConfirm={edited || dirty}
            title="고친 내용을 새 초안으로 바꿀까요?"
            description="이 문항에서 직접 고친 내용이 새 AI 초안으로 바뀌어요."
            confirmLabel="새로 만들기"
            onConfirm={() => actions.generateOne.mutate(item.id)}
            variant="outline"
            className="h-9 px-3"
            disabled={anyGenerating}
          >
            <SparklesIcon data-icon="inline-start" />
            {generating ? '만드는 중' : item.aiDraft == null ? '초안 만들기' : '다시 만들기'}
          </ConfirmButton>
        )}
        {editable && item.questionType === 'CUSTOM' && (
          <Button type="button" variant="ghost" size="icon" className="size-9 rounded-full text-muted-foreground hover:text-destructive" aria-label="문항 삭제" onClick={() => actions.remove.mutate(item.id)}>
            <Trash2Icon />
          </Button>
        )}
      </div>
    </li>
  )
}

function AiConsentCard({ actions }: { actions: Actions }) {
  const [agreed, setAgreed] = useState(false)
  return (
    <div className="raised space-y-4 rounded-[20px] bg-card p-5">
      <h3 className="font-bold">AI 초안을 쓰려면 개인정보 해외 전송에 동의해 주세요</h3>
      <p className="text-sm text-muted-foreground">
        초안은 해외 AI 업체(OpenAI)가 만들기 때문에, 아래 정보가 국외로 전송됩니다. 동의하지 않아도 다른 기능은 그대로 쓸 수 있어요.
      </p>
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
      <Button type="button" disabled={!agreed || actions.agreeAi.isPending} onClick={() => actions.agreeAi.mutate()}>
        동의하고 계속하기
      </Button>
      <ErrorText error={actions.agreeAi.error} />
    </div>
  )
}

function NoteAndPreview({ drafts, actions, onGenerate }: { drafts: Drafts; actions: Actions; onGenerate: () => void }) {
  const [note, setNote] = useState(drafts.note ?? '')
  const noteDirty = note !== (drafts.note ?? '')
  const hasCommon = drafts.items.some((i) => i.questionType !== 'CUSTOM')
  const commonEdited = drafts.items.some((i) => i.questionType !== 'CUSTOM' && i.aiDraft != null && i.answer !== i.aiDraft)
  const busy = actions.generateCommon.isPending || actions.generateOne.isPending || actions.saveNote.isPending

  // 메모를 고친 채로 만들면 먼저 저장해서, 미리보기에 보인 내용 그대로 보낸다
  const generate = async () => {
    if (noteDirty) await actions.saveNote.mutateAsync(note)
    onGenerate()
  }

  return (
    <div className="raised space-y-4 rounded-[20px] bg-card p-5">
      <label className="block space-y-2">
        <span className="font-bold">AI에게 알려 줄 내용 (선택)</span>
        <textarea
          value={note}
          onChange={(e) => setNote(e.target.value.slice(0, NOTE_MAX))}
          disabled={!drafts.editable}
          rows={3}
          placeholder="예: 카페 아르바이트 2년, 웹디자인 학원 수료 예정, 지원금은 교재비로 쓸 계획"
          className={textarea}
        />
        <span className="flex justify-between text-xs text-muted-foreground">
          <span>주민등록번호·연락처·주소 같은 정보는 적지 마세요.</span>
          <span className="tabular-nums">
            {note.length}/{NOTE_MAX}
          </span>
        </span>
      </label>

      <details className="rounded-[14px] bg-accent px-4 py-3 text-sm">
        <summary className="cursor-pointer font-bold">AI에 보내는 정보 보기</summary>
        <dl className="mt-3 grid grid-cols-[auto_1fr] gap-x-4 gap-y-1.5">
          {drafts.aiInput.map((f) => (
            <div key={f.label} className="contents">
              <dt className="text-muted-foreground">{f.label}</dt>
              <dd className="font-semibold">{f.value}</dd>
            </div>
          ))}
          <dt className="text-muted-foreground">메모</dt>
          <dd className="font-semibold whitespace-pre-line">{note.trim() || '(없음)'}</dd>
        </dl>
        <p className="mt-3 text-muted-foreground">
          정책명·소개·지원 내용·신청 방법도 함께 보내요. 이름·이메일·생년월일·정확한 소득 금액은 보내지 않아요.
        </p>
      </details>

      {drafts.editable && (
        <div className="flex flex-wrap items-center gap-3">
          {noteDirty && (
            <Button type="button" variant="outline" disabled={busy} onClick={() => actions.saveNote.mutate(note)}>
              메모 저장
            </Button>
          )}
          <ConfirmButton
            needConfirm={commonEdited}
            title="공통 문항을 새 초안으로 바꿀까요?"
            description="공통 문항 3개에서 직접 고친 내용이 새 AI 초안으로 바뀌어요."
            confirmLabel="새로 만들기"
            onConfirm={generate}
            disabled={busy || drafts.remainingToday === 0}
          >
            <SparklesIcon data-icon="inline-start" />
            {actions.generateCommon.isPending ? '초안을 만드는 중' : hasCommon ? '공통 초안 다시 만들기' : '공통 초안 만들기'}
          </ConfirmButton>
          <span className="text-sm text-muted-foreground tabular-nums">오늘 남은 횟수 {drafts.remainingToday}회</span>
        </div>
      )}
      {actions.generateCommon.isPending && <GeneratingNotice />}
      <ErrorText error={actions.saveNote.error ?? actions.generateCommon.error} />
    </div>
  )
}

function AddQuestion({ actions }: { actions: Actions }) {
  const [question, setQuestion] = useState('')
  const [limit, setLimit] = useState('')

  const submit = (event: FormEvent) => {
    event.preventDefault()
    actions.addCustom.mutate(
      { question: question.trim(), charLimit: limit ? Number(limit) : null },
      {
        onSuccess: () => {
          setQuestion('')
          setLimit('')
        },
      },
    )
  }

  return (
    <form onSubmit={submit} className="space-y-3 rounded-[20px] border border-dashed border-ink/20 p-5">
      <p className="font-bold">내 공고 문항 추가</p>
      <textarea
        value={question}
        onChange={(e) => setQuestion(e.target.value)}
        rows={2}
        maxLength={1000}
        placeholder="공고의 신청서 문항을 붙여넣으세요. 예: 본 사업에 지원하게 된 동기를 작성하시오."
        className={textarea}
        aria-label="공고 문항"
      />
      <div className="flex flex-wrap items-center gap-3">
        <div className="relative">
          <Input
            inputMode="numeric"
            value={limit}
            onChange={(e) => setLimit(e.target.value.replace(/[^0-9]/g, '').slice(0, 4))}
            placeholder="글자 수 제한"
            aria-label="글자 수 제한"
            className="w-36 pr-8"
          />
          <span className="pointer-events-none absolute inset-y-0 right-3 grid place-items-center text-sm text-muted-foreground">자</span>
        </div>
        <Button type="submit" variant="outline" disabled={!question.trim() || actions.addCustom.isPending}>
          문항 추가
        </Button>
      </div>
      <ErrorText error={actions.addCustom.error} />
    </form>
  )
}

export function DraftsSection({ applicationId }: { applicationId: number }) {
  const drafts = useDrafts(applicationId)
  const actions = useDraftActions(applicationId)
  const { pathname } = useLocation()

  if (drafts.isPending) return <Skeleton className="h-48 rounded-[20px] bg-muted" />
  if (drafts.isError) return <p className="text-destructive">신청서 초안을 불러오지 못했습니다. {drafts.error.message}</p>
  const d = drafts.data

  return (
    <div className="space-y-4">
      <p className="rounded-[14px] bg-pass/30 px-4 py-3 text-sm font-semibold">
        AI가 작성한 초안이에요. 사실과 다른 내용이 없는지 확인하고, 공고 양식에 맞게 고쳐서 쓰세요.
      </p>
      {d.profileMissing ? (
        <div className="raised space-y-3 rounded-[20px] bg-card p-5">
          <p className="font-semibold">초안을 만들려면 내 정보를 먼저 입력해 주세요.</p>
          <Button asChild variant="outline">
            <Link to="/onboarding" state={{ from: pathname }}>
              내 정보 입력하기
            </Link>
          </Button>
        </div>
      ) : !d.aiConsent ? (
        <AiConsentCard actions={actions} />
      ) : (
        <NoteAndPreview key={d.note ?? ''} drafts={d} actions={actions} onGenerate={() => actions.generateCommon.mutate()} />
      )}

      {d.items.length > 0 && (
        <ul className="space-y-4">
          {d.items.map((item) => (
            <DraftCard key={`${item.id}-${item.generatedAt ?? ''}-${item.answer.length}`} item={item} editable={d.editable} aiConsent={d.aiConsent} actions={actions} />
          ))}
        </ul>
      )}
      <ErrorText error={actions.generateOne.error ?? actions.saveAnswer.error ?? actions.remove.error} />
      {d.editable && !d.profileMissing && d.aiConsent && <AddQuestion actions={actions} />}
      {d.aiConsent && !d.profileMissing && (
        <div className="text-right">
          <ConfirmButton
            needConfirm
            title="AI 전송 동의를 철회할까요?"
            description="철회하면 다시 동의하기 전까지 AI 초안을 만들 수 없어요. 이미 만든 초안은 그대로 남아요."
            confirmLabel="철회"
            onConfirm={() => actions.withdrawAi.mutate()}
            variant="ghost"
            className="h-8 px-2 text-xs text-muted-foreground"
          >
            AI 전송 동의 철회
          </ConfirmButton>
        </div>
      )}
      {!d.editable && <p className="text-sm text-muted-foreground">끝난 신청이라 초안을 바꿀 수 없어요. 복사는 할 수 있어요.</p>}
    </div>
  )
}
