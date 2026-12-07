import { useSyncExternalStore } from 'react'
import { useQuery } from '@tanstack/react-query'
import { authStore, signIn, signOutLocally } from '@/auth/session'
import { apiRequest } from './client'
import type { Me, MessageResponse, TokenResponse } from './types'

const post = <T,>(path: string, body?: unknown) => apiRequest<T>(path, { method: 'POST', body })

export async function login(email: string, password: string) {
  signIn(await post<TokenResponse>('/auth/login', { email, password }))
}

export async function logout() {
  try {
    await post<void>('/auth/logout')
  } finally {
    signOutLocally()
  }
}

// 탈퇴는 로그인이 필요한 요청이라 액세스 토큰을 붙인다. 성공하면 서버가 리프레시 쿠키도 지운다
export async function withdraw(password: string) {
  await apiRequest<void>('/auth/withdraw', { method: 'POST', body: { password }, auth: true })
  signOutLocally()
}

export const signup = (body: { email: string; password: string; termsAgreed: boolean; privacyAgreed: boolean }) =>
  post<MessageResponse>('/auth/signup', body)

export const resendVerification = (email: string) => post<MessageResponse>('/auth/email-verification/resend', { email })

export const confirmEmail = (token: string) => post<MessageResponse>('/auth/email-verification/confirm', { token })

export const requestPasswordReset = (email: string) => post<MessageResponse>('/auth/password-reset/request', { email })

export const confirmPasswordReset = (token: string, newPassword: string) =>
  post<MessageResponse>('/auth/password-reset/confirm', { token, newPassword })

export function useAuthStatus() {
  return useSyncExternalStore(authStore.subscribe, authStore.getStatus)
}

export function useMe() {
  const status = useAuthStatus()
  return useQuery({
    queryKey: ['me'],
    queryFn: () => apiRequest<Me>('/users/me', { auth: true }),
    enabled: status === 'authenticated',
  })
}
