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

export interface TopUp {
  id: string
  catId: number
  amount: number
  createdAt: string
}

export interface Withdrawal {
  id: string
  catId: number
  amount: number
  status: TransferStatus
  failureCode?: ErrorCode
  createdAt: string
}

/**
 * One line of a cat's activity. A top-up has only the receiving cat (to*); a withdrawal has
 * only the giving cat (from*) and can be DECLINED like a transfer.
 */
export interface ActivityItem {
  type: 'TRANSFER' | 'TOP_UP' | 'WITHDRAWAL'
  id: string
  fromCatId?: number
  fromCatName?: string
  toCatId?: number
  toCatName?: string
  amount: number
  status: TransferStatus
  failureCode?: ErrorCode
  createdAt: string
}

export type ErrorCode =
  | 'VALIDATION_FAILED'
  | 'MALFORMED_REQUEST'
  | 'INVALID_IDEMPOTENCY_KEY'
  | 'UNSUPPORTED_REQUEST'
  | 'CAT_NOT_FOUND'
  | 'INVALID_CAT_NAME'
  | 'IDEMPOTENCY_CONFLICT'
  | 'CAT_NAME_TAKEN'
  | 'CAT_HAS_BALANCE'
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
