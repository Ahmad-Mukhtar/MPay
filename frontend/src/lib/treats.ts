/**
 * Basic input validation only: a whole, positive, safely representable number of treats.
 * Whether the sender can afford it is the backend's decision, not ours.
 */
export function parseAmount(input: string): number | null {
  const trimmed = input.trim()
  if (!/^\d+$/.test(trimmed)) {
    return null
  }
  const amount = Number(trimmed)
  return amount > 0 && Number.isSafeInteger(amount) ? amount : null
}

/** Mirrors the backend's per-request top-up limit. */
export const MAX_TOP_UP = 1_000_000

export function formatTreats(amount: number): string {
  return `${amount.toLocaleString()} ${amount === 1 ? 'treat' : 'treats'}`
}
