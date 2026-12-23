import { authStore, refreshAccessToken } from '@/auth/session'

export class ApiError extends Error {
  readonly status: number
  readonly code: string | undefined

  constructor(status: number, code: string | undefined, message: string) {
    super(message)
    this.status = status
    this.code = code
  }
}

type QueryValue = string | number | undefined | null | readonly string[]

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  params?: Record<string, QueryValue>
  body?: unknown
  auth?: boolean
}

function toQueryString(params: Record<string, QueryValue>): string {
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value == null || value === '') continue
    if (Array.isArray(value)) value.forEach((v) => search.append(key, v))
    else search.append(key, String(value))
  }
  const query = search.toString()
  return query ? `?${query}` : ''
}

// 백엔드 실패 응답은 ProblemDetail(application/problem+json)에 code가 붙어 온다.
// 입력 검증 실패는 errors 배열에 필드별 메시지가 있어 그쪽이 더 구체적이다.
export async function toApiError(response: Response): Promise<ApiError> {
  const problem = await response.json().catch(() => null)
  const message = problem?.errors?.[0]?.message || problem?.detail || '요청을 처리하지 못했습니다.'
  return new ApiError(response.status, problem?.code, message)
}

// 연결이 끊기면 fetch가 영어 TypeError를 던지므로, 화면에 그대로 나가지 않게 한국어 오류로 바꾼다
export function throwNetworkError(): never {
  throw new ApiError(0, 'NETWORK', '인터넷 연결을 확인하고 다시 시도해 주세요.')
}

export async function apiRequest<T>(path: string, { method = 'GET', params = {}, body, auth = false }: RequestOptions = {}): Promise<T> {
  const send = (token: string | null) =>
    fetch(`/api${path}${toQueryString(params)}`, {
      method,
      headers: {
        Accept: 'application/json',
        ...(body !== undefined && { 'Content-Type': 'application/json' }),
        ...(token && { Authorization: `Bearer ${token}` }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    }).catch(throwNetworkError)

  let response = await send(auth ? authStore.getToken() : null)
  // 액세스 토큰이 만료됐거나 새로고침으로 사라졌으면 한 번만 갱신해서 다시 보낸다
  if (auth && response.status === 401) {
    const token = await refreshAccessToken()
    if (token) response = await send(token)
  }
  if (!response.ok) throw await toApiError(response)
  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export function apiGet<T>(path: string, params: Record<string, QueryValue> = {}): Promise<T> {
  return apiRequest<T>(path, { params })
}
