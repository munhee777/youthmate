import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { apiGet } from './client'
import type { ApplicationStatus, CategoryCount, PolicyCategory, PolicyDetail, PolicyPage } from './types'

export interface PolicySearch {
  keyword?: string
  regionCode?: string
  statuses: ApplicationStatus[]
  categories?: PolicyCategory[]
  page: number
  size?: number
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
        category: search.categories,
        page: search.page,
        size: search.size ?? POLICY_PAGE_SIZE,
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

export function useCategoryCounts() {
  return useQuery({
    queryKey: ['policy-categories'],
    queryFn: () => apiGet<CategoryCount[]>('/policies/categories'),
  })
}
