import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { UserMenu } from '@/features/auth/UserMenu'

const NAV = [
  { to: '/policies', label: '정책 찾기' },
  { to: '/policies?status=OPEN', label: '마감 임박' },
  { to: '/policies?status=UPCOMING', label: '모집 예정' },
]

export function AppLayout() {
  const { pathname, search } = useLocation()
  const current = pathname + search

  return (
    <div className="flex min-h-svh flex-col">
      <header className="mx-auto flex h-16 w-full max-w-6xl items-center gap-8 px-4">
        <Link to="/" className="flex items-center gap-2 rounded-md outline-none focus-visible:ring-4 focus-visible:ring-pass">
          <span aria-hidden className="raised-sm size-5 rounded-[6px] bg-pass" />
          <span className="text-lg font-extrabold tracking-[-0.03em]">YouthMate</span>
        </Link>
        <nav className="hidden gap-6 text-[0.95rem] font-bold sm:flex">
          {NAV.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={() =>
                current === item.to ? 'text-foreground underline decoration-pass decoration-4 underline-offset-8' : 'text-muted-foreground hover:text-foreground'
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="ml-auto">
          <UserMenu />
        </div>
      </header>
      <main className="mx-auto w-full max-w-6xl flex-1 px-4 pt-4 pb-20">
        <Outlet />
      </main>
      <footer className="border-t border-border">
        <div className="mx-auto max-w-6xl px-4 py-8 text-sm leading-relaxed text-muted-foreground">
          정책 정보는 온통청년 등 공식 기관에서 수집합니다. 내용이 바뀔 수 있으니 신청 전에 공식 공고를 확인하세요.
        </div>
      </footer>
    </div>
  )
}
