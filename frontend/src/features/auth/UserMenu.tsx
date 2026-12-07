import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useQueryClient } from '@tanstack/react-query'
import { ChevronDownIcon } from 'lucide-react'
import { logout, useAuthStatus, useMe } from '@/api/auth'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel, DropdownMenuSeparator, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { WithdrawDialog } from './WithdrawDialog'

export function UserMenu() {
  const status = useAuthStatus()
  const me = useMe()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [withdrawOpen, setWithdrawOpen] = useState(false)

  if (status === 'loading') return <span aria-hidden className="h-10 w-20" />

  if (status === 'anonymous') {
    return (
      <Button asChild variant="outline" className="h-10 px-4">
        <Link to="/login">로그인</Link>
      </Button>
    )
  }

  const signOut = async () => {
    await logout().catch(() => undefined)
    // 다른 계정으로 다시 로그인했을 때 이전 사용자 정보가 보이지 않게 지운다
    queryClient.removeQueries({ queryKey: ['me'] })
    queryClient.removeQueries({ queryKey: ['profile'] })
    queryClient.removeQueries({ queryKey: ['eligibility'] })
    for (const key of ['activity', 'saved', 'applications', 'application', 'checklist']) queryClient.removeQueries({ queryKey: [key] })
    navigate('/')
  }

  const email = me.data?.email ?? ''
  return (
    <>
      <DropdownMenu>
        <DropdownMenuTrigger asChild>
          <Button variant="outline" className="h-10 max-w-48 gap-1 px-4">
            <span className="truncate">{email ? email.split('@')[0] : '내 계정'}</span>
            <ChevronDownIcon className="size-4 shrink-0" />
          </Button>
        </DropdownMenuTrigger>
        <DropdownMenuContent align="end" className="w-56 rounded-[14px]">
          {email && <DropdownMenuLabel className="truncate font-normal text-muted-foreground">{email}</DropdownMenuLabel>}
          {email && <DropdownMenuSeparator />}
          <DropdownMenuItem onSelect={() => navigate('/eligibility')} className="font-semibold">
            내 판정
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => navigate('/saved')} className="font-semibold">
            관심 정책
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => navigate('/applications')} className="font-semibold">
            내 신청
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={() => navigate('/onboarding')} className="font-semibold">
            내 정보 수정
          </DropdownMenuItem>
          <DropdownMenuItem onSelect={signOut} className="font-semibold">
            로그아웃
          </DropdownMenuItem>
          <DropdownMenuSeparator />
          <DropdownMenuItem onSelect={() => setWithdrawOpen(true)} className="font-semibold text-destructive focus:text-destructive">
            회원 탈퇴
          </DropdownMenuItem>
        </DropdownMenuContent>
      </DropdownMenu>
      <WithdrawDialog open={withdrawOpen} onOpenChange={setWithdrawOpen} />
    </>
  )
}
