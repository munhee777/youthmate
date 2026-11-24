import { Navigate, Outlet, useLocation } from 'react-router'
import { useAuthStatus } from '@/api/auth'

// 로그인이 필요한 화면을 감싼다. 로그인 후 보던 화면으로 돌아오도록 현재 위치를 넘긴다.
export function RequireAuth() {
  const status = useAuthStatus()
  const { pathname, search } = useLocation()

  if (status === 'loading') return null
  if (status === 'anonymous') return <Navigate to="/login" replace state={{ from: pathname + search }} />
  return <Outlet />
}
