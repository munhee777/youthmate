import type { ApplicationProgress } from '@/api/types'

export const PROGRESS_LABEL: Record<ApplicationProgress, string> = {
  PREPARING: '준비 중',
  SUBMITTED: '제출함',
  APPROVED: '선정',
  REJECTED: '미선정',
  WITHDRAWN: '그만둠',
}

export const PROGRESS_TONE: Record<ApplicationProgress, string> = {
  PREPARING: 'bg-sky text-ink',
  SUBMITTED: 'bg-primary text-primary-foreground',
  APPROVED: 'bg-jade text-white',
  REJECTED: 'bg-muted text-muted-foreground',
  WITHDRAWN: 'bg-muted text-muted-foreground',
}

export const IN_PROGRESS: ApplicationProgress[] = ['PREPARING', 'SUBMITTED']
export const FINISHED: ApplicationProgress[] = ['APPROVED', 'REJECTED', 'WITHDRAWN']

// 상태 버튼으로 보여 줄 전이. 서버 ApplicationProgress.allowedNext()의 부분집합이다
// (제출함의 '그만두기'는 제출 전으로 되돌린 뒤에만, 선정·미선정에서 제출 전으로 가는 길은 '결과 정정하기' 안에 둔다)
const NEXT: Record<ApplicationProgress, ApplicationProgress[]> = {
  PREPARING: ['SUBMITTED', 'WITHDRAWN'],
  SUBMITTED: ['APPROVED', 'REJECTED', 'PREPARING'],
  APPROVED: ['SUBMITTED'],
  REJECTED: ['SUBMITTED'],
  WITHDRAWN: [],
}

export function nextActions(current: ApplicationProgress) {
  return NEXT[current].map((to) => ({ to, label: actionLabel(current, to) }))
}

function actionLabel(from: ApplicationProgress, to: ApplicationProgress) {
  if (to === 'SUBMITTED') return from === 'PREPARING' ? '제출했어요' : '결과 정정하기'
  if (to === 'APPROVED') return '선정됐어요'
  if (to === 'REJECTED') return '미선정됐어요'
  if (to === 'PREPARING') return '아직 제출 전이에요'
  return '그만두기'
}
