import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiRequest } from './client'
import type { DraftItem, Drafts } from './types'

const base = (applicationId: number) => `/users/me/applications/${applicationId}/drafts`

export function useDrafts(applicationId: number) {
  return useQuery({
    queryKey: ['drafts', applicationId],
    queryFn: () => apiRequest<Drafts>(base(applicationId), { auth: true }),
  })
}

// 문항 하나가 바뀌면 목록 캐시의 그 문항만 바꾼다
function useReplaceItem(applicationId: number) {
  const queryClient = useQueryClient()
  return (item: DraftItem) =>
    queryClient.setQueryData<Drafts>(['drafts', applicationId], (prev) =>
      prev ? { ...prev, items: prev.items.map((i) => (i.id === item.id ? item : i)) } : prev,
    )
}

export function useDraftActions(applicationId: number) {
  const queryClient = useQueryClient()
  const key = ['drafts', applicationId]
  const replaceItem = useReplaceItem(applicationId)
  const refresh = () => queryClient.invalidateQueries({ queryKey: key })

  return {
    agreeAi: useMutation({
      mutationFn: () => apiRequest<void>('/users/me/consents/ai-transfer', { method: 'PUT', auth: true }),
      onSuccess: refresh,
    }),
    withdrawAi: useMutation({
      mutationFn: () => apiRequest<void>('/users/me/consents/ai-transfer', { method: 'DELETE', auth: true }),
      onSuccess: refresh,
    }),
    saveNote: useMutation({
      mutationFn: (note: string) => apiRequest<void>(`${base(applicationId)}/note`, { method: 'PUT', auth: true, body: { note } }),
      onSuccess: refresh,
    }),
    generateCommon: useMutation({
      mutationFn: () => apiRequest<Drafts>(`${base(applicationId)}/common`, { method: 'POST', auth: true }),
      onSuccess: (data) => queryClient.setQueryData(key, data),
    }),
    addCustom: useMutation({
      mutationFn: (body: { question: string; charLimit: number | null }) =>
        apiRequest<DraftItem>(`${base(applicationId)}/custom`, { method: 'POST', auth: true, body }),
      onSuccess: refresh,
    }),
    generateOne: useMutation({
      mutationFn: (draftId: number) => apiRequest<DraftItem>(`${base(applicationId)}/${draftId}/generate`, { method: 'POST', auth: true }),
      // 남은 횟수가 바뀌므로 목록도 다시 받는다
      onSuccess: (item) => {
        replaceItem(item)
        refresh()
      },
    }),
    saveAnswer: useMutation({
      mutationFn: ({ draftId, answer }: { draftId: number; answer: string }) =>
        apiRequest<DraftItem>(`${base(applicationId)}/${draftId}`, { method: 'PUT', auth: true, body: { answer } }),
      onSuccess: replaceItem,
    }),
    remove: useMutation({
      mutationFn: (draftId: number) => apiRequest<void>(`${base(applicationId)}/${draftId}`, { method: 'DELETE', auth: true }),
      onSuccess: refresh,
    }),
  }
}
