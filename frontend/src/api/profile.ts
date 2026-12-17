import { useQuery } from '@tanstack/react-query'
import { useAuthStatus } from './auth'
import { ApiError, apiRequest } from './client'
import { useSidoList } from './regions'
import type { Profile, ProfileRequest } from './types'

// 아직 입력하지 않았으면 404가 오므로 null로 바꿔 "새로 입력"으로 다룬다
export function useProfile(enabled = true) {
  return useQuery({
    queryKey: ['profile'],
    queryFn: () =>
      apiRequest<Profile>('/users/me/profile', { auth: true }).catch((error) => {
        if (error instanceof ApiError && error.code === 'PROFILE_NOT_FOUND') return null
        throw error
      }),
    enabled,
  })
}

export interface MyRegion {
  sido: string
  sigungu: string
  sigunguName: string
}

// 내 지역(목록 필터의 기본값). 로그인하지 않았거나 프로필이 없으면 null, 아직 확인 중이면 undefined
export function useMyRegion(): MyRegion | null | undefined {
  const status = useAuthStatus()
  const profile = useProfile(status === 'authenticated')
  const sidoList = useSidoList()
  if (status === 'anonymous') return null
  if (status === 'loading' || profile.isPending || sidoList.isPending) return undefined
  const region = profile.data?.residenceRegion
  const sido = sidoList.data?.find((r) => r.name === region?.sidoName)
  if (!region || !sido) return null
  return { sido: sido.code, sigungu: region.code, sigunguName: region.sigunguName }
}

export const saveProfile = (body: ProfileRequest) => apiRequest<Profile>('/users/me/profile', { method: 'PUT', body, auth: true })
