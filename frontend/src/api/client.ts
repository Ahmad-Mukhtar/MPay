import type { ActivityItem, Cat, ErrorCode, ProblemDetail, TopUp, Transfer, TransferRequest, Withdrawal } from './types'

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
   * a 5xx. A money request retried after such an error must reuse its idempotency key.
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
  if (response.status === 204) {
    return undefined as T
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

export function createCat(name: string): Promise<Cat> {
  return request<Cat>('/api/cats', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name }),
  })
}

export function deleteCat(catId: number): Promise<void> {
  return request<void>(`/api/cats/${catId}`, { method: 'DELETE' })
}

export function getActivity(catId: number, limit: number): Promise<ActivityItem[]> {
  return request<ActivityItem[]>(`/api/cats/${catId}/activity?limit=${limit}`)
}

export function topUp(catId: number, amount: number, idempotencyKey: string): Promise<TopUp> {
  return postWithKey<TopUp>(`/api/cats/${catId}/top-ups`, { amount }, idempotencyKey)
}

/** Rejects with INSUFFICIENT_FUNDS (422) when the jar holds fewer treats; that decline is recorded. */
export function withdraw(catId: number, amount: number, idempotencyKey: string): Promise<Withdrawal> {
  return postWithKey<Withdrawal>(`/api/cats/${catId}/withdrawals`, { amount }, idempotencyKey)
}

export function sendTransfer(body: TransferRequest, idempotencyKey: string): Promise<Transfer> {
  return postWithKey<Transfer>('/api/transfers', body, idempotencyKey)
}

function postWithKey<T>(path: string, body: unknown, idempotencyKey: string): Promise<T> {
  return request<T>(path, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'Idempotency-Key': idempotencyKey,
    },
    body: JSON.stringify(body),
  })
}
