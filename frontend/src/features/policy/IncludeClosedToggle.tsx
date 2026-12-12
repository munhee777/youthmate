import { useId } from 'react'
import { Checkbox } from '@/components/ui/checkbox'

export function IncludeClosedToggle({ checked, onChange }: { checked: boolean; onChange: (checked: boolean) => void }) {
  const id = useId()
  return (
    <div className="flex items-center gap-2">
      <Checkbox id={id} checked={checked} onCheckedChange={(v) => onChange(v === true)} className="size-5 rounded-[6px] border-ink/40" />
      <label htmlFor={id} className="text-sm font-semibold">
        마감 포함
      </label>
    </div>
  )
}
