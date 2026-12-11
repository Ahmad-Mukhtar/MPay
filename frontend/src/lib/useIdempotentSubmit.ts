import { useCallback, useRef } from 'react'
import { ApiError } from '../api/client'

export type SubmitResult<T> =
  | { kind: 'busy' }
  | { kind: 'done'; value: T }
  | { kind: 'failed'; error: unknown; outcomeUnknown: boolean }

/**
 * Safe submission for requests that move treats.
 *
 * - A second submit while one is in flight is ignored. This uses a ref, not state, because a
 *   double-click fires twice before React re-renders the disabled button.
 * - The idempotency key is kept only while the outcome is unknown (no response, or a 5xx), so
 *   pressing the button again retries the same request instead of moving treats twice.
 * - Call {@link forgetKey} whenever the user changes the request: a different request must never
 *   reuse the previous attempt's key.
 */
export function useIdempotentSubmit(newIdempotencyKey: () => string) {
  const inFlight = useRef(false)
  const pendingKey = useRef<string | null>(null)

  const forgetKey = useCallback(() => {
    pendingKey.current = null
  }, [])

  const submit = useCallback(
    async <T>(action: (idempotencyKey: string) => Promise<T>): Promise<SubmitResult<T>> => {
      if (inFlight.current) {
        return { kind: 'busy' }
      }
      const key = pendingKey.current ?? newIdempotencyKey()
      pendingKey.current = key
      inFlight.current = true
      try {
        const value = await action(key)
        pendingKey.current = null
        return { kind: 'done', value }
      } catch (error) {
        const outcomeUnknown = error instanceof ApiError && error.outcomeUnknown
        if (!outcomeUnknown) {
          pendingKey.current = null
        }
        return { kind: 'failed', error, outcomeUnknown }
      } finally {
        inFlight.current = false
      }
    },
    [newIdempotencyKey],
  )

  return { submit, forgetKey }
}
