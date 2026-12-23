import { Link, useLocation, useNavigate } from 'react-router'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { HeartIcon } from 'lucide-react'
import { cn } from 'cn'
import { useAuthStatus } from '@/api/auth'
import { startApplication, usePolicyActivity, useToggleSaved } from '@/api/applications'
import { ApiError } from '@/api/client'
import { Button } from '@/components/ui/button'

// 정책 상세의 관심 저장·신청 준비 버튼. 로그인하지 않았으면 로그인으로 보낸다
export function PolicyActions({ policyId, closed }: { policyId: number; closed: boolean }) {
  const status = useAuthStatus()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const queryClient = useQueryClient()
  const activity = usePolicyActivity(policyId, status === 'authenticated')
  const toggle = useToggleSaved(policyId)
  const start = useMutation({
    mutationFn: () => startApplication(policyId),
    onSuccess: (detail) => {
      queryClient.invalidateQueries({ queryKey: ['activity', policyId] })
      queryClient.invalidateQueries({ queryKey: ['applications'] })
      navigate(`/applications/${detail.application.id}`)
    },
    onError: (error) => {
      // 다른 탭에서 이미 시작했다면 버튼을 "진행 중인 신청 보기"로 바꾼다
      if (error instanceof ApiError && error.code === 'APPLICATION_IN_PROGRESS') {
        queryClient.invalidateQueries({ queryKey: ['activity', policyId] })
      }
    },
  })

  const requireLogin = () => navigate('/login', { state: { from: pathname } })
  const saved = activity.data?.saved ?? false
  const activeId = activity.data?.activeApplicationId

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap gap-2">
        <Button
          variant="outline"
          aria-pressed={saved}
          disabled={status === 'loading' || (status === 'authenticated' && !activity.data)}
          onClick={() => (status === 'authenticated' ? toggle.mutate(!saved) : requireLogin())}
        >
          <HeartIcon data-icon="inline-start" className={cn(saved && 'fill-[#ff5a7a] text-[#ff5a7a]')} />
          {saved ? '저장됨' : '관심 저장'}
        </Button>
        {activeId ? (
          <Button asChild variant="outline">
            <Link to={`/applications/${activeId}`}>진행 중인 신청 보기</Link>
          </Button>
        ) : (
          <Button
            variant="outline"
            disabled={start.isPending || status === 'loading'}
            onClick={() => (status === 'authenticated' ? start.mutate() : requireLogin())}
          >
            {start.isPending ? '준비하는 중' : closed ? '신청 기록 남기기' : '신청 준비 시작'}
          </Button>
        )}
      </div>
      {closed && !activeId && (
        <p className="text-sm text-muted-foreground">모집이 끝났어요. 이미 신청했다면 진행 상황을 기록할 수 있어요.</p>
      )}
      {toggle.isError && <p role="alert" className="text-sm font-semibold text-destructive">{toggle.error.message}</p>}
      {start.isError && !(start.error instanceof ApiError && start.error.code === 'APPLICATION_IN_PROGRESS') && (
        <p role="alert" className="text-sm font-semibold text-destructive">{start.error.message}</p>
      )}
    </div>
  )
}
