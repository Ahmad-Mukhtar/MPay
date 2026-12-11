// Mirrors the backend's JSON contract. Amounts are whole treats (integers).

export interface Cat {
  id: number
  name: string
  balance: number
}

export interface TransferRequest {
  fromCatId: number
  toCatId: number
  amount: number
}

export type TransferStatus = 'COMPLETED' | 'DECLINED'

export interface Transfer {
  id: string
  fromCatId: number
  toCatId: number
  amount: number
  status: TransferStatus
  failureCode?: ErrorCode
  createdAt: string
}

export interface TransferHistoryItem extends Transfer {
  fromCatName: string
  toCatName: string
}

export type ErrorCode =
  | 'VALIDATION_FAILED'
  | 'MALFORMED_REQUEST'
  | 'INVALID_IDEMPOTENCY_KEY'
  | 'UNSUPPORTED_REQUEST'
  | 'CAT_NOT_FOUND'
  | 'IDEMPOTENCY_CONFLICT'
  | 'SELF_TRANSFER'
  | 'INSUFFICIENT_FUNDS'
  | 'INTERNAL_ERROR'

/** RFC 9457 problem details, as returned by the backend for every error. */
export interface ProblemDetail {
  type?: string
  title?: string
  status: number
  detail?: string
  code?: ErrorCode
}
