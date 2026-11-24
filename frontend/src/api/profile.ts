import { useQuery } from '@tanstack/react-query'
import { ApiError, apiRequest } from './client'
import type { Profile, ProfileRequest } from './types'

// 아직 입력하지 않았으면 404가 오므로 null로 바꿔 "새로 입력"으로 다룬다
export function useProfile() {
  return useQuery({
    queryKey: ['profile'],
    queryFn: () =>
      apiRequest<Profile>('/users/me/profile', { auth: true }).catch((error) => {
        if (error instanceof ApiError && error.code === 'PROFILE_NOT_FOUND') return null
        throw error
      }),
  })
}

export const saveProfile = (body: ProfileRequest) => apiRequest<Profile>('/users/me/profile', { method: 'PUT', body, auth: true })
