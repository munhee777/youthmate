import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { ChevronDownIcon } from 'lucide-react'
import { logout, useAuthStatus, useMe } from '@/api/auth'
import { Button } from '@/components/ui/button'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel, DropdownMenuSeparator, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { WithdrawDialog } from './WithdrawDialog'

export function UserMenu() {
  const status = useAuthStatus()
  const me = useMe()
  const navigate = useNavigate()
  const { pathname, search } = useLocation()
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
          {/* 이미 내 정보 화면이면 자기 자신으로 돌아오는 from을 넘기지 않는다 */}
          <DropdownMenuItem
            onSelect={() => navigate('/onboarding', pathname === '/onboarding' ? undefined : { state: { from: pathname + search } })}
            className="font-semibold"
          >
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
