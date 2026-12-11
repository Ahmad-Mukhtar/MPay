import type { Cat, ErrorCode, ProblemDetail, Transfer, TransferHistoryItem, TransferRequest } from './types'

/** Client-side code for "the request never got a response". */
export const NETWORK_ERROR = 'NETWORK_ERROR'

export class ApiError extends Error {
  readonly status: number | null
  readonly code: ErrorCode | typeof NETWORK_ERROR | undefined

  constructor(status: number | null, code: ApiError['code'], message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }

  /**
   * True when we cannot know whether the server acted on the request: no response at all, or
   * a 5xx. A transfer retried after such an error must reuse its idempotency key.
   */
  get outcomeUnknown(): boolean {
    return this.status === null || this.status >= 500
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(path, init)
  } catch {
    throw new ApiError(null, NETWORK_ERROR, 'Network request failed')
  }
  if (!response.ok) {
    throw await toApiError(response)
  }
  return (await response.json()) as T
}

async function toApiError(response: Response): Promise<ApiError> {
  try {
    const problem = (await response.json()) as ProblemDetail
    return new ApiError(response.status, problem.code, problem.detail ?? response.statusText)
  } catch {
    return new ApiError(response.status, undefined, response.statusText)
  }
}

export function listCats(): Promise<Cat[]> {
  return request<Cat[]>('/api/cats')
}

export function getHistory(catId: number, limit: number): Promise<TransferHistoryItem[]> {
  return request<TransferHistoryItem[]>(`/api/cats/${catId}/transfers?limit=${limit}`)
}

export function sendTransfer(body: TransferRequest, idempotencyKey: string): Promise<Transfer> {
  return request<Transfer>('/api/transfers', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Idempotency-Key': idempotencyKey,
    },
    body: JSON.stringify(body),
  })
}
