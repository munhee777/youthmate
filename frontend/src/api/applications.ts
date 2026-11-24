import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiRequest } from './client'
import type {
  ApplicationDetail,
  ApplicationPage,
  ApplicationProgress,
  Checklist,
  PolicyActivity,
  SavedPolicyPage,
} from './types'

export const LIST_PAGE_SIZE = 20

export function usePolicyActivity(policyId: number, enabled: boolean) {
  return useQuery({
    queryKey: ['activity', policyId],
    queryFn: () => apiRequest<PolicyActivity>(`/users/me/policies/${policyId}/activity`, { auth: true }),
    enabled,
  })
}

// 버튼은 바로 바꾸고, 요청이 실패하면 이전 값으로 되돌린다
export function useToggleSaved(policyId: number) {
  const queryClient = useQueryClient()
  const key = ['activity', policyId]
  return useMutation({
    mutationFn: (save: boolean) =>
      apiRequest<void>(`/users/me/saved-policies/${policyId}`, { method: save ? 'PUT' : 'DELETE', auth: true }),
    onMutate: async (save) => {
      await queryClient.cancelQueries({ queryKey: key })
      const previous = queryClient.getQueryData<PolicyActivity>(key)
      if (previous) queryClient.setQueryData(key, { ...previous, saved: save })
      return { previous }
    },
    onError: (_error, _save, context) => {
      if (context?.previous) queryClient.setQueryData(key, context.previous)
    },
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: key })
      queryClient.invalidateQueries({ queryKey: ['saved'] })
    },
  })
}

export function useSavedPolicies(page: number) {
  return useQuery({
    queryKey: ['saved', page],
    queryFn: () => apiRequest<SavedPolicyPage>('/users/me/saved-policies', { auth: true, params: { page, size: LIST_PAGE_SIZE } }),
    placeholderData: keepPreviousData,
  })
}

export function useApplications(statuses: ApplicationProgress[], page: number) {
  return useQuery({
    queryKey: ['applications', statuses, page],
    queryFn: () =>
      apiRequest<ApplicationPage>('/users/me/applications', {
        auth: true,
        params: { status: statuses, page, size: LIST_PAGE_SIZE },
      }),
    placeholderData: keepPreviousData,
  })
}

export function useApplication(id: number, enabled: boolean) {
  return useQuery({
    queryKey: ['application', id],
    queryFn: () => apiRequest<ApplicationDetail>(`/users/me/applications/${id}`, { auth: true }),
    enabled,
  })
}

export function useChecklist(id: number, enabled: boolean) {
  return useQuery({
    queryKey: ['checklist', id],
    queryFn: () => apiRequest<Checklist>(`/users/me/applications/${id}/checklist`, { auth: true }),
    enabled,
  })
}

export const startApplication = (policyId: number) =>
  apiRequest<ApplicationDetail>('/users/me/applications', { method: 'POST', auth: true, body: { policyId } })

export const changeApplicationStatus = (id: number, status: ApplicationProgress, submittedAt?: string) =>
  apiRequest<ApplicationDetail>(`/users/me/applications/${id}/status`, {
    method: 'PATCH',
    auth: true,
    body: { status, submittedAt },
  })

export const setChecklistItem = (id: number, itemId: number, done: boolean) =>
  apiRequest<void>(`/users/me/applications/${id}/checklist/${itemId}`, { method: done ? 'PUT' : 'DELETE', auth: true })
