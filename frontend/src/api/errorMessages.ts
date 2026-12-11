import { ApiError, NETWORK_ERROR } from './client'

const FALLBACK = 'Something went wrong. Please try again.'

const MESSAGES: Partial<Record<NonNullable<ApiError['code']>, string>> = {
  INSUFFICIENT_FUNDS: 'Not enough treats in the jar for that. Try a smaller amount.',
  SELF_TRANSFER: "A cat can't send treats to itself. Pick another cat.",
  CAT_NOT_FOUND: "We couldn't find that cat. Refresh the page and pick again.",
  VALIDATION_FAILED: 'Please enter a whole number of treats greater than zero.',
  MALFORMED_REQUEST: 'Please enter a whole number of treats greater than zero.',
  IDEMPOTENCY_CONFLICT: 'This request clashed with an earlier one. Please try again.',
  [NETWORK_ERROR]: "Can't reach MeowPay. Check your connection, then press Send again.",
  INTERNAL_ERROR: 'MeowPay had a hiccup. Press Send again; the treats will not be sent twice.',
}

/** Turns any error into a sentence for the user. The UI never shows raw server text. */
export function friendlyMessage(error: unknown): string {
  if (error instanceof ApiError && error.code) {
    return MESSAGES[error.code] ?? FALLBACK
  }
  return FALLBACK
}
