import { describe, expect, it } from 'vitest'
import { ApiError, NETWORK_ERROR } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'

describe('friendlyMessage', () => {
  it.each([
    ['INSUFFICIENT_FUNDS', /not enough treats/i],
    ['SELF_TRANSFER', /itself/i],
    ['CAT_NOT_FOUND', /couldn't find that cat/i],
    ['IDEMPOTENCY_CONFLICT', /clashed/i],
    ['VALIDATION_FAILED', /whole number/i],
    ['CAT_NAME_TAKEN', /already exists/i],
    ['CAT_HAS_BALANCE', /still has treats/i],
    ['INVALID_CAT_NAME', /letters, numbers/i],
    [NETWORK_ERROR, /can't reach meowpay/i],
  ] as const)('maps %s to a friendly sentence', (code, expected) => {
    expect(friendlyMessage(new ApiError(400, code, 'raw server text'))).toMatch(expected)
  })

  it('never shows raw server text', () => {
    expect(friendlyMessage(new ApiError(418, undefined, 'raw server text'))).not.toContain('raw')
  })

  it('falls back for unexpected errors', () => {
    expect(friendlyMessage(new Error('boom'))).toBe('Something went wrong. Please try again.')
  })
})
