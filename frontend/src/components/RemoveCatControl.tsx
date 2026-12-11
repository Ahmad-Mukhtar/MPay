import { useRef, useState } from 'react'
import { deleteCat, withdraw } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'
import { newIdempotencyKey as randomKey } from '../lib/idempotencyKey'
import { formatTreats } from '../lib/treats'
import { useIdempotentSubmit } from '../lib/useIdempotentSubmit'

interface Props {
  cat: Cat
  onRemoved: () => void
  /** Called after treats were taken out here, so the balance and activity refresh. */
  onSettled: () => void
  remove?: typeof deleteCat
  takeOut?: typeof withdraw
  newIdempotencyKey?: () => string
}

type Step =
  | { kind: 'idle' }
  | { kind: 'confirming' }
  | { kind: 'working' }
  | { kind: 'error'; message: string }

/**
 * Removing a cat needs an empty jar, so no treats are lost; the server enforces the same rule.
 * With treats left, the confirm step offers to take them all out first. Render with
 * key={cat.id} so a half-finished confirmation never carries over to another cat.
 */
export function RemoveCatControl({
  cat,
  onRemoved,
  onSettled,
  remove = deleteCat,
  takeOut = withdraw,
  newIdempotencyKey = randomKey,
}: Props) {
  const [step, setStep] = useState<Step>({ kind: 'idle' })
  const { submit, forgetKey } = useIdempotentSubmit(newIdempotencyKey)
  // "Take out all" means a different request once the balance changed; never reuse its key then.
  const lastTakeOutAmount = useRef<number | null>(null)

  async function confirmRemove() {
    setStep({ kind: 'working' })
    try {
      await remove(cat.id)
      onRemoved()
    } catch (error) {
      setStep({ kind: 'error', message: friendlyMessage(error) })
      onSettled()
    }
  }

  async function takeOutAll() {
    if (lastTakeOutAmount.current !== cat.balance) {
      forgetKey()
      lastTakeOutAmount.current = cat.balance
    }
    setStep({ kind: 'working' })
    const result = await submit((key) => takeOut(cat.id, cat.balance, key))
    if (result.kind === 'busy') {
      return
    }
    if (result.kind === 'failed') {
      setStep({ kind: 'error', message: friendlyMessage(result.error) })
      if (result.outcomeUnknown) {
        return
      }
    } else {
      setStep({ kind: 'confirming' })
    }
    onSettled()
  }

  if (step.kind === 'idle' || step.kind === 'error') {
    return (
      <div className="remove-cat">
        <button type="button" className="button-link" onClick={() => setStep({ kind: 'confirming' })}>
          Remove {cat.name}
        </button>
        {step.kind === 'error' && (
          <p className="status status-error" role="alert">
            {step.message}
          </p>
        )}
      </div>
    )
  }

  const working = step.kind === 'working'
  const hasTreats = cat.balance > 0
  return (
    <div className="remove-cat is-confirming" role="group" aria-label={`Confirm removing ${cat.name}`}>
      <p>
        {hasTreats
          ? `${cat.name} still has ${formatTreats(cat.balance)}. Take them out or send them to another cat first.`
          : `Remove ${cat.name}? Their past activity stays in other cats' history.`}
      </p>
      <div className="remove-actions">
        {hasTreats ? (
          <button type="button" className="button-danger" disabled={working} onClick={takeOutAll}>
            {working ? 'Taking out…' : `Take out all ${formatTreats(cat.balance)}`}
          </button>
        ) : (
          <button type="button" className="button-danger" disabled={working} onClick={confirmRemove}>
            {working ? 'Removing…' : `Remove ${cat.name}`}
          </button>
        )}
        <button
          type="button"
          className="button-quiet"
          disabled={working}
          onClick={() => setStep({ kind: 'idle' })}
        >
          Keep {cat.name}
        </button>
      </div>
    </div>
  )
}
