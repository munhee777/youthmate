import type { ComponentProps } from 'react'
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

interface Props extends Omit<ComponentProps<typeof Button>, 'onClick'> {
  needConfirm: boolean
  title: string
  description: string
  confirmLabel: string
  onConfirm: () => void
}

// 확인이 필요할 때만 창을 띄우고, 아니면 바로 실행한다
export function ConfirmButton({ needConfirm, title, description, confirmLabel, onConfirm, ...button }: Props) {
  if (!needConfirm) return <Button {...button} onClick={onConfirm} />
  return (
    <AlertDialog>
      <AlertDialogTrigger asChild>
        <Button {...button} />
      </AlertDialogTrigger>
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>{title}</AlertDialogTitle>
          <AlertDialogDescription>{description}</AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel>취소</AlertDialogCancel>
          <AlertDialogAction onClick={onConfirm}>{confirmLabel}</AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  )
}
