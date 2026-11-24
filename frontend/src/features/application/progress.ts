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

// 서버 ApplicationProgress.allowedNext()와 같은 전이 규칙. 화면에는 갈 수 있는 상태만 버튼으로 보여 준다
const NEXT: Record<ApplicationProgress, ApplicationProgress[]> = {
  PREPARING: ['SUBMITTED', 'WITHDRAWN'],
  SUBMITTED: ['APPROVED', 'REJECTED', 'WITHDRAWN', 'PREPARING'],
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
