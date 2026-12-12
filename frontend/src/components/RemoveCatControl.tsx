import { useRef, useState } from 'react'
import { deleteCat, sendTransfer } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'
import { newIdempotencyKey as randomKey } from '../lib/idempotencyKey'
import { formatTreats } from '../lib/treats'
import { useIdempotentSubmit } from '../lib/useIdempotentSubmit'
import { CatPicker } from './CatPicker'

interface Props {
  cat: Cat
  /** Every cat, to choose who receives the treats of a cat being removed. */
  cats: Cat[]
  onRemoved: () => void
  /** Called after treats moved here, so balances and activity refresh. */
  onSettled: () => void
  remove?: typeof deleteCat
  send?: typeof sendTransfer
  newIdempotencyKey?: () => string
}

type Step =
  | { kind: 'idle' }
  | { kind: 'confirming' }
  | { kind: 'working' }
  | { kind: 'error'; message: string }

/**
 * Removing a cat needs an empty jar, so no treats are lost; the server enforces the same rule.
 * With treats left, the confirm step asks which cat should get them, sends them there as a
 * normal transfer, then removes the cat. Render with key={cat.id} so a half-finished
 * confirmation never carries over to another cat.
 */
export function RemoveCatControl({
  cat,
  cats,
  onRemoved,
  onSettled,
  remove = deleteCat,
  send = sendTransfer,
  newIdempotencyKey = randomKey,
}: Props) {
  const [step, setStep] = useState<Step>({ kind: 'idle' })
  const [heirId, setHeirId] = useState<number | null>(null)
  const { submit, forgetKey } = useIdempotentSubmit(newIdempotencyKey)
  // A different recipient or amount is a different transfer: never reuse the last attempt's key.
  const lastTransfer = useRef<string | null>(null)

  const others = cats.filter((other) => other.id !== cat.id)
  const heir = others.find((other) => other.id === heirId)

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

  async function sendAllAndRemove() {
    if (!heir) {
      return
    }
    const request = `${heir.id}:${cat.balance}`
    if (lastTransfer.current !== request) {
      forgetKey()
      lastTransfer.current = request
    }
    setStep({ kind: 'working' })
    const result = await submit((key) =>
      send({ fromCatId: cat.id, toCatId: heir.id, amount: cat.balance }, key),
    )
    if (result.kind === 'busy') {
      return
    }
    if (result.kind === 'failed') {
      setStep({ kind: 'error', message: friendlyMessage(result.error) })
      // Unknown outcome: keep the key and leave the balance alone until the retry answers.
      if (!result.outcomeUnknown) {
        onSettled()
      }
      return
    }
    // The treats are with the other cat now; removing is the same step as for an empty jar.
    await confirmRemove()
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
  const keep = (
    <button type="button" className="button-quiet" disabled={working} onClick={() => setStep({ kind: 'idle' })}>
      Keep {cat.name}
    </button>
  )

  if (cat.balance === 0) {
    return (
      <div className="remove-cat is-confirming" role="group" aria-label={`Confirm removing ${cat.name}`}>
        <p>Remove {cat.name}? Their past activity stays in other cats' history.</p>
        <div className="remove-actions">
          <button type="button" className="button-danger" disabled={working} onClick={confirmRemove}>
            {working ? 'Removing…' : `Remove ${cat.name}`}
          </button>
          {keep}
        </div>
      </div>
    )
  }

  if (others.length === 0) {
    return (
      <div className="remove-cat is-confirming" role="group" aria-label={`Confirm removing ${cat.name}`}>
        <p>
          {cat.name} still has {formatTreats(cat.balance)} and is your only cat. Add another cat to give them to,
          then remove {cat.name}.
        </p>
        <div className="remove-actions">{keep}</div>
      </div>
    )
  }

  return (
    <div className="remove-cat is-confirming" role="group" aria-label={`Confirm removing ${cat.name}`}>
      <p>
        {cat.name} still has {formatTreats(cat.balance)}. Choose a cat to give them to; then {cat.name} is removed.
      </p>
      <CatPicker label="Give treats to" cats={others} selectedId={heirId} onSelect={setHeirId} />
      <div className="remove-actions">
        <button type="button" className="button-danger" disabled={working || !heir} onClick={sendAllAndRemove}>
          {working ? 'Sending…' : `Send ${formatTreats(cat.balance)} and remove ${cat.name}`}
        </button>
        {keep}
      </div>
    </div>
  )
}
