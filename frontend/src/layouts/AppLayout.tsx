import { Link, NavLink, Outlet, ScrollRestoration, useLocation } from 'react-router'
import { useAuthStatus } from '@/api/auth'
import { UserMenu } from '@/features/auth/UserMenu'

const NAV = [
  { to: '/policies', label: '정책 찾기' },
  { to: '/policies?status=OPEN', label: '모집 중' },
  { to: '/policies?status=UPCOMING', label: '모집 예정' },
  { to: '/policies?status=TO_BE_ANNOUNCED', label: '기간 미정' },
]

export function AppLayout() {
  const { pathname, search } = useLocation()
  const current = pathname + search
  // 메인은 3D 장면이 화면 끝까지 차야 해서 본문 폭 제한을 두지 않는다
  const isHome = pathname === '/'
  const nav = useAuthStatus() === 'authenticated' ? [...NAV, { to: '/eligibility', label: '내 판정' }, { to: '/saved', label: '관심 정책' }, { to: '/applications', label: '내 신청' }] : NAV
  const links = nav.map((item) => (
    <NavLink
      key={item.to}
      to={item.to}
      className={() =>
        current === item.to ? 'text-foreground underline decoration-blue decoration-4 underline-offset-8' : 'text-muted-foreground hover:text-foreground'
      }
    >
      {item.label}
    </NavLink>
  ))

  return (
    <div className="flex min-h-svh flex-col">
      <ScrollRestoration />
      <header className="sticky top-0 z-40 border-b border-white/70 bg-white/65 backdrop-blur-xl">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center gap-8 px-4">
          <Link to="/" className="flex items-center gap-2 rounded-md outline-none focus-visible:ring-4 focus-visible:ring-primary/40">
            <span aria-hidden className="raised-sm size-5 rounded-[6px] bg-pass" />
            <span className="text-lg font-extrabold tracking-[-0.03em]">청년핏</span>
          </Link>
          <nav className="hidden gap-6 text-[0.95rem] font-bold whitespace-nowrap lg:flex">{links}</nav>
          <div className="ml-auto">
            <UserMenu />
          </div>
        </div>
        {/* 좁은 화면에서는 같은 메뉴를 헤더 아래 한 줄로 두고 옆으로 넘겨 본다 */}
        <nav
          aria-label="주요 메뉴"
          className="flex gap-5 overflow-x-auto px-4 pb-2.5 text-[0.9rem] font-bold whitespace-nowrap [scrollbar-width:none] lg:hidden [&::-webkit-scrollbar]:hidden"
        >
          {links}
        </nav>
      </header>
      <main className={isHome ? 'flex-1' : 'mx-auto w-full max-w-6xl flex-1 px-4 pt-8 pb-20'}>
        <Outlet />
      </main>
      <footer className="border-t border-border">
        <div className="mx-auto max-w-6xl px-4 py-8 text-sm leading-relaxed text-muted-foreground">
          <p>정책 정보는 온통청년 등 공식 기관에서 수집합니다. 내용이 바뀔 수 있으니 신청 전에 공식 공고를 확인하세요.</p>
          <p className="mt-2 flex gap-4 font-semibold">
            <Link to="/terms" className="hover:text-foreground">이용약관</Link>
            <Link to="/privacy" className="hover:text-foreground">개인정보 처리방침</Link>
          </p>
        </div>
      </footer>
    </div>
  )
}
