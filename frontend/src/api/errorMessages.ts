import { ApiError, NETWORK_ERROR } from './client'

const FALLBACK = 'Something went wrong. Please try again.'

const MESSAGES: Partial<Record<NonNullable<ApiError['code']>, string>> = {
  INSUFFICIENT_FUNDS: 'Not enough treats in the jar for that. Try a smaller amount.',
  SELF_TRANSFER: "A cat can't send treats to itself. Pick another cat.",
  CAT_NOT_FOUND: "We couldn't find that cat. Refresh the page and pick again.",
  VALIDATION_FAILED: 'Please enter a whole number of treats greater than zero.',
  MALFORMED_REQUEST: 'Please enter a whole number of treats greater than zero.',
  INVALID_CAT_NAME: "Names can use letters, numbers, spaces, ' - and . (up to 50 characters).",
  CAT_NAME_TAKEN: 'A cat with that name already exists. Pick another name.',
  CAT_HAS_BALANCE: 'This cat still has treats. Send them to another cat first.',
  IDEMPOTENCY_CONFLICT: 'This request clashed with an earlier one. Please try again.',
  [NETWORK_ERROR]: "Can't reach MeowPay. Check your connection, then try again.",
  INTERNAL_ERROR: 'MeowPay had a hiccup. Try again; treats are never moved twice.',
}

/** Turns any error into a sentence for the user. The UI never shows raw server text. */
export function friendlyMessage(error: unknown): string {
  if (error instanceof ApiError && error.code) {
    return MESSAGES[error.code] ?? FALLBACK
  }
  return FALLBACK
}
