import { useState, type ComponentProps, type ReactNode } from 'react'
import { CheckIcon, EyeIcon, EyeOffIcon } from 'lucide-react'
import { cn } from 'cn'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { PASSWORD_RULES } from './password'

export function Field({ id, label, children }: { id: string; label: string; children: ReactNode }) {
  return (
    <div className="space-y-2">
      <Label htmlFor={id} className="font-bold">
        {label}
      </Label>
      {children}
    </div>
  )
}

export function PasswordInput(props: Omit<ComponentProps<typeof Input>, 'type'>) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="relative">
      <Input {...props} type={visible ? 'text' : 'password'} className="pr-12" />
      <button
        type="button"
        onClick={() => setVisible((v) => !v)}
        aria-label={visible ? '비밀번호 숨기기' : '비밀번호 보기'}
        className="absolute inset-y-0 right-0 grid w-12 place-items-center rounded-r-[14px] text-muted-foreground outline-none hover:text-foreground focus-visible:text-foreground"
      >
        {visible ? <EyeOffIcon className="size-5" /> : <EyeIcon className="size-5" />}
      </button>
    </div>
  )
}

export function PasswordRules({ value, id }: { value: string; id?: string }) {
  return (
    <ul id={id} className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
      {PASSWORD_RULES.map((rule) => {
        const ok = rule.test(value)
        return (
          <li key={rule.label} className={cn('flex items-center gap-1 font-semibold', ok ? 'text-jade' : 'text-muted-foreground')}>
            <CheckIcon className={cn('size-4', !ok && 'opacity-40')} aria-hidden />
            {rule.label}
            <span className="sr-only">{ok ? '충족' : '미충족'}</span>
          </li>
        )
      })}
    </ul>
  )
}

export function FormAlert({ tone = 'error', children }: { tone?: 'error' | 'success'; children: ReactNode }) {
  return (
    <div
      role={tone === 'error' ? 'alert' : 'status'}
      className={cn(
        'space-y-3 rounded-[14px] px-4 py-3 text-sm leading-relaxed font-semibold',
        tone === 'error' ? 'bg-destructive/10 text-destructive' : 'bg-jade/12 text-ink',
      )}
    >
      {children}
    </div>
  )
}
