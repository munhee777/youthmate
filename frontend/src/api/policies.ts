import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { apiGet } from './client'
import type { ApplicationStatus, PolicyDetail, PolicyPage } from './types'

export interface PolicySearch {
  keyword?: string
  regionCode?: string
  statuses: ApplicationStatus[]
  page: number
}

export const POLICY_PAGE_SIZE = 20

export function usePolicies(search: PolicySearch) {
  return useQuery({
    queryKey: ['policies', search],
    queryFn: () =>
      apiGet<PolicyPage>('/policies', {
        keyword: search.keyword,
        regionCode: search.regionCode,
        status: search.statuses,
        page: search.page,
        size: POLICY_PAGE_SIZE,
      }),
    placeholderData: keepPreviousData,
  })
}

export function usePolicy(id: number) {
  return useQuery({
    queryKey: ['policy', id],
    queryFn: () => apiGet<PolicyDetail>(`/policies/${id}`),
    enabled: Number.isInteger(id) && id > 0,
  })
}
