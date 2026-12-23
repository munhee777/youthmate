import { StrictMode, type ComponentType } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { ApiError } from '@/api/client'
import { RequireAuth } from '@/auth/RequireAuth'
import { authStore, refreshAccessToken } from '@/auth/session'
import { AppLayout } from '@/layouts/AppLayout'
import { ErrorPage } from '@/pages/ErrorPage'
import { HomePage } from '@/pages/HomePage'
import './index.css'

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 60_000,
      // 4xx는 다시 요청해도 같은 결과라 재시도하지 않는다(네트워크 오류는 status 0이라 재시도한다)
      retry: (count, error) => !(error instanceof ApiError && error.status >= 400 && error.status < 500) && count < 2,
    },
  },
})

// 로그아웃·세션 만료·다른 탭 로그아웃 어느 경로든 다음 사용자에게 이전 사용자 정보가 보이지 않게 지운다
const USER_QUERIES = ['me', 'profile', 'eligibility', 'policies-ai', 'activity', 'saved', 'applications', 'application', 'checklist', 'drafts']
authStore.subscribe(() => {
  if (authStore.getStatus() !== 'anonymous') return
  for (const key of USER_QUERIES) queryClient.removeQueries({ queryKey: [key] })
})

// 액세스 토큰은 새로고침하면 사라지므로, 로그인한 적이 있으면 리프레시 쿠키로 바로 복원한다
if (authStore.getStatus() === 'loading') refreshAccessToken().catch(() => undefined)

// 첫 화면인 홈만 기본 번들에 두고, 나머지 화면은 처음 열 때 내려받는다
const page = <K extends string>(load: () => Promise<Record<K, ComponentType>>, name: K) => async () => ({
  Component: (await load())[name],
})

const router = createBrowserRouter([
  {
    element: <AppLayout />,
    HydrateFallback: () => null,
    errorElement: <ErrorPage />,
    children: [
      {
        // 메뉴는 남기고 본문만 오류 화면으로 바꾼다
        errorElement: <ErrorPage />,
        children: [
          { path: '/', element: <HomePage /> },
          { path: '/policies', lazy: page(() => import('@/pages/PolicyListPage'), 'PolicyListPage') },
          { path: '/policies/:id', lazy: page(() => import('@/pages/PolicyDetailPage'), 'PolicyDetailPage') },
          { path: '/terms', lazy: page(() => import('@/pages/TermsPage'), 'TermsPage') },
          { path: '/privacy', lazy: page(() => import('@/pages/PrivacyPage'), 'PrivacyPage') },
          { path: '/login', lazy: page(() => import('@/pages/auth/LoginPage'), 'LoginPage') },
          { path: '/signup', lazy: page(() => import('@/pages/auth/SignupPage'), 'SignupPage') },
          { path: '/signup/sent', lazy: page(() => import('@/pages/auth/SignupSentPage'), 'SignupSentPage') },
          { path: '/verify-email', lazy: page(() => import('@/pages/auth/VerifyEmailPage'), 'VerifyEmailPage') },
          { path: '/forgot-password', lazy: page(() => import('@/pages/auth/ForgotPasswordPage'), 'ForgotPasswordPage') },
          { path: '/reset-password', lazy: page(() => import('@/pages/auth/ResetPasswordPage'), 'ResetPasswordPage') },
          {
            element: <RequireAuth />,
            children: [
              { path: '/onboarding', lazy: page(() => import('@/pages/OnboardingPage'), 'OnboardingPage') },
              { path: '/eligibility', lazy: page(() => import('@/pages/EligibilityPage'), 'EligibilityPage') },
              { path: '/saved', lazy: page(() => import('@/pages/SavedPoliciesPage'), 'SavedPoliciesPage') },
              { path: '/applications', lazy: page(() => import('@/pages/ApplicationsPage'), 'ApplicationsPage') },
              { path: '/applications/:id', lazy: page(() => import('@/pages/ApplicationDetailPage'), 'ApplicationDetailPage') },
            ],
          },
          { path: '*', lazy: page(() => import('@/pages/NotFoundPage'), 'NotFoundPage') },
        ],
      },
    ],
  },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  </StrictMode>,
)
