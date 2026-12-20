import { cn } from 'cn'

interface Props {
  labels: string[]
  active: number
  visible: boolean
  onSelect: (index: number) => void
}

// 지금 어느 구간인지 보여 주고 원하는 구간으로 바로 이동한다
export function JourneyNav({ labels, active, visible, onSelect }: Props) {
  return (
    <nav
      aria-label="메인 구간"
      className={cn(
        'glass fixed bottom-5 left-1/2 z-30 flex max-w-[calc(100vw-2rem)] -translate-x-1/2 gap-1 overflow-x-auto rounded-full p-1.5 [scrollbar-width:none] transition-[opacity,translate] duration-300',
        !visible && 'pointer-events-none translate-y-4 opacity-0',
        // 좁은 화면의 첫 구간에서는 검색 버튼을 가린다
        active === 0 && 'max-md:invisible',
      )}
    >
      {labels.map((label, i) => (
        <button
          key={label}
          type="button"
          onClick={() => onSelect(i)}
          aria-current={i === active ? 'step' : undefined}
          className={cn(
            'shrink-0 rounded-full px-3.5 py-2 text-[0.82rem] font-bold whitespace-nowrap outline-none transition-colors focus-visible:ring-3 focus-visible:ring-primary/40 sm:px-4',
            i === active ? 'bg-primary text-primary-foreground shadow-[0_8px_18px_-8px_rgb(47_107_255/0.9)]' : 'text-ink/70 hover:bg-white/80',
          )}
        >
          {label}
        </button>
      ))}
    </nav>
  )
}
