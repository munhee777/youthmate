import { useQuery } from '@tanstack/react-query'
import { apiGet } from './client'
import type { Region } from './types'

export function useSidoList() {
  return useQuery({
    queryKey: ['regions'],
    queryFn: () => apiGet<Region[]>('/regions'),
    staleTime: Infinity,
  })
}

export function useSigunguList(sidoCode: string | undefined) {
  return useQuery({
    queryKey: ['regions', sidoCode],
    queryFn: () => apiGet<Region[]>(`/regions/${sidoCode}/children`),
    enabled: !!sidoCode,
    staleTime: Infinity,
  })
}
