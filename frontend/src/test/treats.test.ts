import { describe, expect, it } from 'vitest'
import { formatTreats, parseAmount } from '../lib/treats'

describe('parseAmount', () => {
  it.each([
    ['25', 25],
    [' 7 ', 7],
  ])('accepts the whole number %j', (input, expected) => {
    expect(parseAmount(input)).toBe(expected)
  })

  it.each(['', '0', '-5', '1.5', '1e3', 'abc', '12abc', '99999999999999999999'])(
    'rejects %j',
    (input) => {
      expect(parseAmount(input)).toBeNull()
    },
  )
})

describe('formatTreats', () => {
  it('uses the singular for one treat', () => {
    expect(formatTreats(1)).toBe('1 treat')
    expect(formatTreats(2)).toBe('2 treats')
  })
})
