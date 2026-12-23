// client.ts와 서로 import하므로 함수 안에서만 쓴다
import { throwNetworkError, toApiError } from '@/api/client'
import type { TokenResponse } from '@/api/types'

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

// 리프레시 쿠키는 HttpOnly라 읽을 수 없어서, 로그인한 적이 있는지만 표시해 비로그인 방문자의 불필요한 갱신 요청을 줄인다
const SESSION_HINT = 'youthmate.session'
const REFRESH_LOCK = 'youthmate.refresh'

// XSS로 빼 가기 어렵도록 액세스 토큰은 메모리에만 둔다
let accessToken: string | null = null
let status: AuthStatus = localStorage.getItem(SESSION_HINT) ? 'loading' : 'anonymous'
const listeners = new Set<() => void>()

function notify() {
  listeners.forEach((listener) => listener())
}

function setSession(token: string | null) {
  accessToken = token
  status = token ? 'authenticated' : 'anonymous'
  if (token) localStorage.setItem(SESSION_HINT, '1')
  else localStorage.removeItem(SESSION_HINT)
  notify()
}

export const authStore = {
  subscribe(listener: () => void) {
    listeners.add(listener)
    return () => listeners.delete(listener)
  },
  getStatus: () => status,
  getToken: () => accessToken,
}

export function signIn(tokens: TokenResponse) {
  setSession(tokens.accessToken)
}

export function signOutLocally() {
  setSession(null)
}

let refreshing: Promise<string | null> | null = null

// 서버는 이미 쓴 리프레시 토큰이 다시 오면 그 사용자의 세션을 모두 끊는다.
// 그래서 탭 안에서는 진행 중인 요청을 같이 기다리고, 탭 사이는 Web Lock으로 차례를 지킨다.
export function refreshAccessToken(): Promise<string | null> {
  refreshing ??= withRefreshLock(requestRefresh).finally(() => {
    refreshing = null
  })
  return refreshing
}

function withRefreshLock(task: () => Promise<string | null>) {
  return navigator.locks ? navigator.locks.request(REFRESH_LOCK, task) : task()
}

async function requestRefresh(): Promise<string | null> {
  try {
    const response = await fetch('/api/auth/token/refresh', { method: 'POST' }).catch(throwNetworkError)
    if (response.status === 401) {
      setSession(null)
      return null
    }
    if (!response.ok) throw await toApiError(response)
    const tokens = (await response.json()) as TokenResponse
    setSession(tokens.accessToken)
    return tokens.accessToken
  } catch (error) {
    // 서버가 잠시 안 될 때는 세션 표시를 지우지 않고, 처음 복원 중이었다면 비로그인으로만 보여 준다
    if (status === 'loading') {
      status = 'anonymous'
      notify()
    }
    throw error
  }
}

// 다른 탭에서 로그아웃하면 이 탭도 따라간다
window.addEventListener('storage', (event) => {
  if (event.key === SESSION_HINT && event.newValue === null && accessToken) setSession(null)
})
