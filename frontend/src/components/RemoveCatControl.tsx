import { useState } from 'react'
import { deleteCat } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'

interface Props {
  cat: Cat
  onRemoved: () => void
  remove?: typeof deleteCat
}

type Step = { kind: 'idle' } | { kind: 'confirming' } | { kind: 'removing' } | { kind: 'error'; message: string }

/**
 * Removing is only possible with an empty jar, so no treats are ever lost; the server enforces
 * the same rule. Render with key={cat.id} so a half-finished confirmation never carries over to
 * another cat.
 */
export function RemoveCatControl({ cat, onRemoved, remove = deleteCat }: Props) {
  const [step, setStep] = useState<Step>({ kind: 'idle' })

  if (cat.balance > 0) {
    return <p className="remove-cat muted">To remove {cat.name}, first send away all their treats.</p>
  }

  async function confirmRemove() {
    setStep({ kind: 'removing' })
    try {
      await remove(cat.id)
      onRemoved()
    } catch (error) {
      setStep({ kind: 'error', message: friendlyMessage(error) })
    }
  }

  if (step.kind === 'confirming' || step.kind === 'removing') {
    const removing = step.kind === 'removing'
    return (
      <div className="remove-cat" role="group" aria-label={`Remove ${cat.name}`}>
        <p>Remove {cat.name}? Their past activity stays in other cats' history.</p>
        <div className="remove-actions">
          <button type="button" className="button-danger" disabled={removing} onClick={confirmRemove}>
            {removing ? 'Removing…' : `Remove ${cat.name}`}
          </button>
          <button type="button" className="button-quiet" disabled={removing} onClick={() => setStep({ kind: 'idle' })}>
            Keep {cat.name}
          </button>
        </div>
      </div>
    )
  }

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
