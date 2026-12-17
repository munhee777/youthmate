import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError, apiRequest } from './client'
import type { AssessmentStatus, ConditionAnswer, Eligibility, EligibilityPage, MyPolicyResult } from './types'

export const ELIGIBILITY_PAGE_SIZE = 20

export function useEligibilityList(result: AssessmentStatus, page: number, includeClosed: boolean, enabled: boolean) {
  return useQuery({
    queryKey: ['eligibility', 'list', result, page, includeClosed],
    queryFn: () =>
      apiRequest<EligibilityPage>('/users/me/eligibility', {
        auth: true,
        params: { result, page, size: ELIGIBILITY_PAGE_SIZE, includeClosed: includeClosed ? 'true' : undefined },
      }),
    placeholderData: keepPreviousData,
    enabled,
  })
}

// 정책 목록 카드 배지용. 프로필이 없으면 빈 배열이라 배지를 그리지 않는다
export function useMyResults(policyIds: number[], enabled: boolean) {
  return useQuery({
    queryKey: ['eligibility', 'statuses', policyIds],
    queryFn: () =>
      apiRequest<MyPolicyResult[]>('/users/me/eligibility/statuses', { auth: true, params: { policyIds: policyIds.join(',') } }),
    enabled: enabled && policyIds.length > 0,
  })
}

// 프로필이 없으면 판정할 수 없으므로 null로 바꿔 "정보 입력" 안내를 보여 준다.
// 민감 조건의 답(sensitiveAnswers)은 저장하지 않으므로 화면에만 두고 요청 본문으로 보내 다시 계산한다
export function usePolicyEligibility(policyId: number, enabled: boolean, sensitiveAnswers: Record<number, ConditionAnswer> = {}) {
  const hasSensitive = Object.keys(sensitiveAnswers).length > 0
  return useQuery({
    queryKey: ['eligibility', 'policy', policyId, sensitiveAnswers],
    queryFn: () =>
      apiRequest<Eligibility>(`/policies/${policyId}/eligibility`, {
        auth: true,
        ...(hasSensitive && { method: 'POST', body: sensitiveAnswers }),
      }).catch((error) => {
        if (error instanceof ApiError && error.code === 'PROFILE_NOT_FOUND') return null
        throw error
      }),
    // 민감 조건 답을 바꿔 다시 계산하는 동안 이전 판정을 그대로 보여 준다(다른 정책으로 옮기면 쓰지 않는다)
    placeholderData: (previous, previousQuery) => (previousQuery?.queryKey[2] === policyId ? previous : undefined),
    enabled,
  })
}

// answer가 null이면 답을 지운다
export function useAnswerCondition(policyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ conditionId, answer }: { conditionId: number; answer: ConditionAnswer | null }) =>
      apiRequest<void>(`/policies/${policyId}/conditions/${conditionId}/answer`, {
        method: answer ? 'PUT' : 'DELETE',
        body: answer ? { answer } : undefined,
        auth: true,
      }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['eligibility', 'policy', policyId] }),
  })
}
