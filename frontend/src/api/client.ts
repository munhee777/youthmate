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

// 백엔드 실패 응답은 ProblemDetail(application/problem+json)에 code가 붙어 온다
export async function apiGet<T>(path: string, params: Record<string, QueryValue> = {}): Promise<T> {
  const response = await fetch(`/api${path}${toQueryString(params)}`, {
    headers: { Accept: 'application/json' },
  })
  if (!response.ok) {
    const problem = await response.json().catch(() => null)
    throw new ApiError(response.status, problem?.code, problem?.detail ?? '요청을 처리하지 못했습니다.')
  }
  return response.json() as Promise<T>
}
