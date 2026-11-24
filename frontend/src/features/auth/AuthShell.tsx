import type { ReactNode } from 'react'

interface Props {
  title: string
  description?: ReactNode
  children: ReactNode
  footer?: ReactNode
}

function PassIllustration() {
  return (
    <div aria-hidden className="relative h-44 w-64 rotate-[-7deg]">
      <div className="absolute inset-0 translate-x-5 translate-y-4 rotate-[9deg] rounded-[20px] bg-white/70" />
      <div className="absolute inset-0 flex flex-col justify-between rounded-[20px] bg-pass p-5 text-ink shadow-[inset_0_1px_0_rgb(255_255_255/0.6),0_24px_40px_-16px_rgb(20_50_140/0.55)]">
        <div className="flex items-center justify-between">
          <span className="text-sm font-black tracking-[-0.02em]">YouthMate 청년 패스</span>
          <img src="/icons/3d/admission_tickets.png" alt="" className="size-10" />
        </div>
        <div className="space-y-1.5">
          <div className="h-2.5 w-32 rounded-full bg-ink/80" />
          <div className="h-2.5 w-20 rounded-full bg-ink/35" />
        </div>
        <div className="flex items-end justify-between border-t-2 border-dashed border-ink/25 pt-3">
          <span className="text-xs font-bold">내 조건 맞춤</span>
          <span className="flex gap-[3px]">
            {[3, 1, 2, 1, 3, 2, 1, 1, 3, 2].map((w, i) => (
              <span key={i} className="h-6 bg-ink" style={{ width: w * 2 }} />
            ))}
          </span>
        </div>
      </div>
    </div>
  )
}

export function AuthShell({ title, description, children, footer }: Props) {
  return (
    <div className="raised mx-auto grid max-w-4xl overflow-hidden rounded-[32px] bg-card md:grid-cols-[0.9fr_1.1fr]">
      <aside className="relative hidden flex-col justify-between gap-10 bg-[linear-gradient(165deg,#3f7dff_0%,#8db8ff_55%,#dbe8ff_100%)] p-10 md:flex">
        <div
          aria-hidden
          className="absolute inset-0 opacity-[0.18] [background-image:radial-gradient(white_1px,transparent_1px)] [background-size:22px_22px]"
        />
        <p className="relative text-2xl leading-snug font-black tracking-[-0.03em] text-balance text-white">
          로그인하면 내 조건으로 받을 수 있는 정책부터 보여 드려요
        </p>
        <div className="relative flex justify-center pb-6">
          <PassIllustration />
        </div>
      </aside>
      <section className="space-y-6 px-6 py-10 sm:px-12 sm:py-12">
        <header className="space-y-2">
          <h1 className="text-[1.75rem] leading-tight font-black tracking-[-0.04em]">{title}</h1>
          {description && <p className="leading-relaxed text-muted-foreground">{description}</p>}
        </header>
        {children}
        {footer && <div className="border-t border-dashed border-ink/20 pt-5 text-sm text-muted-foreground">{footer}</div>}
      </section>
    </div>
  )
}
