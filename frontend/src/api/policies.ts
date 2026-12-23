import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiGet, apiRequest } from './client'
import type { AiSearchItem, ApplicationStatus, CategoryCount, PolicyCategory, PolicyDetail, PolicyPage } from './types'

export interface PolicySearch {
  keyword?: string
  regionCode?: string
  statuses: ApplicationStatus[]
  categories?: PolicyCategory[]
  page: number
  size?: number
}

export const POLICY_PAGE_SIZE = 20

export function usePolicies(search: PolicySearch, enabled = true) {
  return useQuery({
    enabled,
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

export function usePolicy(id: number, enabled = true) {
  return useQuery({
    queryKey: ['policy', id],
    queryFn: () => apiGet<PolicyDetail>(`/policies/${id}`),
    enabled: enabled && Number.isInteger(id) && id > 0,
  })
}

export function useCategoryCounts() {
  return useQuery({
    queryKey: ['policy-categories'],
    queryFn: () => apiGet<CategoryCount[]>('/policies/categories'),
  })
}

export interface AiSearch {
  q: string
  regionCode?: string
  statuses: ApplicationStatus[]
  categories: PolicyCategory[]
  includeClosed: boolean
  ignoreQueryRegion?: boolean
}

// eligibilityAvailable가 false면 프로필이 없어 myResult가 모두 null이다
export interface AiSearchResult extends Omit<PolicyPage, 'items'> {
  items: AiSearchItem[]
  lowRelevance: boolean
  keywordMatches: AiSearchItem[]
  eligibilityAvailable: boolean
  queryRegion: string | null
  nameKeyword: string | null
}

// 상위 20개 고정이라 페이지가 없다. 유료 호출이고 하루 횟수 제한이 있어 실패해도, 뒤로 가기·탭 복귀에도 다시 부르지 않는다
export function useAiSearch(search: AiSearch, enabled: boolean) {
  return useQuery({
    queryKey: ['policies-ai', search],
    queryFn: () =>
      apiRequest<AiSearchResult>('/policies/ai-search', {
        params: {
          q: search.q,
          regionCode: search.regionCode,
          status: search.statuses,
          category: search.categories,
          includeClosed: search.includeClosed ? 'true' : undefined,
          ignoreQueryRegion: search.ignoreQueryRegion ? 'true' : undefined,
        },
        auth: true,
      }),
    enabled,
    retry: false,
    staleTime: Infinity,
    refetchOnWindowFocus: false,
    refetchOnMount: false,
  })
}

// 동의는 AI 검색과 초안이 함께 쓰므로 바뀌면 양쪽 캐시를 맞춘다
export function useAgreeAiTransfer(onSuccess: () => void) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => apiRequest<void>('/users/me/consents/ai-transfer', { method: 'PUT', auth: true }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['drafts'] })
      onSuccess()
    },
  })
}

export function useWithdrawAiTransfer() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => apiRequest<void>('/users/me/consents/ai-transfer', { method: 'DELETE', auth: true }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['drafts'] })
      // 보던 결과를 지우고 다시 요청하면 서버가 동의부터 확인해 동의 화면으로 돌아간다
      queryClient.resetQueries({ queryKey: ['policies-ai'] })
    },
  })
}
