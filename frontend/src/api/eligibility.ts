import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { ApiError, apiRequest } from './client'
import type { AssessmentStatus, Eligibility, EligibilityPage } from './types'

export const ELIGIBILITY_PAGE_SIZE = 20

export function useEligibilityList(result: AssessmentStatus, page: number, enabled: boolean) {
  return useQuery({
    queryKey: ['eligibility', 'list', result, page],
    queryFn: () =>
      apiRequest<EligibilityPage>('/users/me/eligibility', {
        auth: true,
        params: { result, page, size: ELIGIBILITY_PAGE_SIZE },
      }),
    placeholderData: keepPreviousData,
    enabled,
  })
}

// 프로필이 없으면 판정할 수 없으므로 null로 바꿔 "정보 입력" 안내를 보여 준다
export function usePolicyEligibility(policyId: number, enabled: boolean) {
  return useQuery({
    queryKey: ['eligibility', 'policy', policyId],
    queryFn: () =>
      apiRequest<Eligibility>(`/policies/${policyId}/eligibility`, { auth: true }).catch((error) => {
        if (error instanceof ApiError && error.code === 'PROFILE_NOT_FOUND') return null
        throw error
      }),
    enabled,
  })
}
