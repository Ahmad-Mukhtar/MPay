import { useId, useState, type FormEvent } from 'react'
import { friendlyMessage } from '../api/errorMessages'
import { formatTreats, parseAmount } from '../lib/treats'
import { useIdempotentSubmit } from '../lib/useIdempotentSubmit'

type Status =
  | { kind: 'idle' }
  | { kind: 'working' }
  | { kind: 'success'; message: string }
  | { kind: 'error'; message: string }

interface Props {
  label: string
  /** Verb for the button, e.g. "Add" gives "Add 40 treats". */
  verb: string
  busyLabel: string
  max?: number
  perform: (amount: number, idempotencyKey: string) => Promise<unknown>
  successMessage: (amount: number) => string
  /** Called after the server gave a definitive answer, so balances and activity can refresh. */
  onSettled: () => void
  newIdempotencyKey: () => string
}

/** One amount field that adds or takes out treats for a single cat. */
export function TreatAmountForm({
  label,
  verb,
  busyLabel,
  max,
  perform,
  successMessage,
  onSettled,
  newIdempotencyKey,
}: Props) {
  const [amountText, setAmountText] = useState('')
  const [status, setStatus] = useState<Status>({ kind: 'idle' })
  const { submit, forgetKey } = useIdempotentSubmit(newIdempotencyKey)
  const id = useId()

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const amount = parseAmount(amountText)
    if (amount === null || (max !== undefined && amount > max)) {
      setStatus({
        kind: 'error',
        message:
          max === undefined
            ? 'Enter a whole number of treats greater than zero.'
            : `Enter a whole number of treats from 1 to ${max.toLocaleString()}.`,
      })
      return
    }

    setStatus({ kind: 'working' })
    const result = await submit((key) => perform(amount, key))
    if (result.kind === 'busy') {
      return
    }
    if (result.kind === 'done') {
      setAmountText('')
      setStatus({ kind: 'success', message: successMessage(amount) })
      onSettled()
      return
    }
    if (!result.outcomeUnknown) {
      onSettled()
    }
    setStatus({ kind: 'error', message: friendlyMessage(result.error) })
  }

  const working = status.kind === 'working'
  const amountPreview = parseAmount(amountText)

  return (
    <form className="action-form" onSubmit={handleSubmit} noValidate>
      <fieldset disabled={working}>
        <label htmlFor={id}>{label}</label>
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

      <button type="submit" disabled={working}>
        {working ? busyLabel : amountPreview ? `${verb} ${formatTreats(amountPreview)}` : `${verb} treats`}
      </button>

      <p className={`status status-${status.kind}`} role={status.kind === 'error' ? 'alert' : 'status'}>
        {status.kind === 'success' || status.kind === 'error' ? status.message : ''}
      </p>
    </form>
  )
}
