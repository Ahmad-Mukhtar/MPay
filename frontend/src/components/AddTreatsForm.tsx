import { useId, useState, type FormEvent } from 'react'
import { topUp } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'
import { newIdempotencyKey as randomKey } from '../lib/idempotencyKey'
import { formatTreats, MAX_TOP_UP, parseAmount } from '../lib/treats'
import { useIdempotentSubmit } from '../lib/useIdempotentSubmit'

type Status =
  | { kind: 'idle' }
  | { kind: 'adding' }
  | { kind: 'success'; message: string }
  | { kind: 'error'; message: string }

/** Render with key={cat.id}, like SendTreatsForm. */
interface Props {
  cat: Cat
  onSettled: () => void
  add?: typeof topUp
  newIdempotencyKey?: () => string
}

export function AddTreatsForm({ cat, onSettled, add = topUp, newIdempotencyKey = randomKey }: Props) {
  const [amountText, setAmountText] = useState('')
  const [status, setStatus] = useState<Status>({ kind: 'idle' })
  const { submit, forgetKey } = useIdempotentSubmit(newIdempotencyKey)
  const id = useId()

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const amount = parseAmount(amountText)
    if (amount === null || amount > MAX_TOP_UP) {
      setStatus({
        kind: 'error',
        message: `Enter a whole number of treats from 1 to ${MAX_TOP_UP.toLocaleString()}.`,
      })
      return
    }

    setStatus({ kind: 'adding' })
    const result = await submit((key) => add(cat.id, amount, key))
    if (result.kind === 'busy') {
      return
    }
    if (result.kind === 'done') {
      setAmountText('')
      setStatus({ kind: 'success', message: `Added ${formatTreats(amount)} to ${cat.name}.` })
      onSettled()
      return
    }
    if (!result.outcomeUnknown) {
      onSettled()
    }
    setStatus({ kind: 'error', message: friendlyMessage(result.error) })
  }

  const adding = status.kind === 'adding'
  const amountPreview = parseAmount(amountText)

  return (
    <form className="panel top-up-form" onSubmit={handleSubmit} noValidate>
      <h2>Add treats</h2>
      <fieldset disabled={adding}>
        <label htmlFor={id}>Treats to add to {cat.name}</label>
        <div className="amount-field">
          <input
            id={id}
            type="text"
            inputMode="numeric"
            autoComplete="off"
            placeholder="0"
            value={amountText}
            onChange={(e) => {
              forgetKey()
              setAmountText(e.target.value)
            }}
          />
          <span className="amount-unit">treats</span>
        </div>
      </fieldset>

      <button type="submit" className="button-quiet" disabled={adding}>
        {adding ? 'Adding…' : amountPreview ? `Add ${formatTreats(amountPreview)}` : 'Add treats'}
      </button>

      <p className={`status status-${status.kind}`} role={status.kind === 'error' ? 'alert' : 'status'}>
        {status.kind === 'success' || status.kind === 'error' ? status.message : ''}
      </p>
    </form>
  )
}
