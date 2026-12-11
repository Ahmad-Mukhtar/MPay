import { useId, useRef, useState, type FormEvent } from 'react'
import { ApiError, sendTransfer } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'
import { formatTreats, parseAmount } from '../lib/treats'

type Status =
  | { kind: 'idle' }
  | { kind: 'sending' }
  | { kind: 'success'; message: string }
  | { kind: 'error'; message: string }

/** Render with key={sender.id}: switching sender remounts the form, clearing state and keys. */
interface Props {
  sender: Cat
  cats: Cat[]
  /** Called after the server gave a definitive answer, so balances and history can refresh. */
  onSettled: () => void
  send?: typeof sendTransfer
  newIdempotencyKey?: () => string
}

export function SendTreatsForm({
  sender,
  cats,
  onSettled,
  send = sendTransfer,
  newIdempotencyKey = () => crypto.randomUUID(),
}: Props) {
  const [recipientId, setRecipientId] = useState('')
  const [amountText, setAmountText] = useState('')
  const [status, setStatus] = useState<Status>({ kind: 'idle' })
  // A ref, not state: a double-click fires twice before React re-renders the disabled button.
  const inFlight = useRef(false)
  // Kept only while the outcome of the last attempt is unknown, so "Send" again is a safe retry.
  const pendingKey = useRef<string | null>(null)
  const ids = useId()

  const recipients = cats.filter((cat) => cat.id !== sender.id)

  function changeRequest(update: () => void) {
    // A different request must never reuse the previous attempt's key.
    pendingKey.current = null
    update()
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (inFlight.current) {
      return
    }
    const recipient = recipients.find((cat) => String(cat.id) === recipientId)
    if (!recipient) {
      setStatus({ kind: 'error', message: 'Pick a cat to send treats to.' })
      return
    }
    const amount = parseAmount(amountText)
    if (amount === null) {
      setStatus({ kind: 'error', message: 'Enter a whole number of treats greater than zero.' })
      return
    }

    const key = pendingKey.current ?? newIdempotencyKey()
    pendingKey.current = key
    inFlight.current = true
    setStatus({ kind: 'sending' })
    try {
      await send({ fromCatId: sender.id, toCatId: recipient.id, amount }, key)
      pendingKey.current = null
      setAmountText('')
      setStatus({ kind: 'success', message: `Sent ${formatTreats(amount)} to ${recipient.name}.` })
      onSettled()
    } catch (error) {
      const outcomeUnknown = error instanceof ApiError && error.outcomeUnknown
      if (!outcomeUnknown) {
        pendingKey.current = null
        onSettled()
      }
      setStatus({ kind: 'error', message: friendlyMessage(error) })
    } finally {
      inFlight.current = false
    }
  }

  const sending = status.kind === 'sending'
  const amountPreview = parseAmount(amountText)

  return (
    <form className="send-form" onSubmit={handleSubmit} noValidate>
      <h2>Send treats</h2>
      <fieldset disabled={sending}>
        <label htmlFor={`${ids}-recipient`}>To</label>
        <select
          id={`${ids}-recipient`}
          value={recipientId}
          onChange={(e) => changeRequest(() => setRecipientId(e.target.value))}
        >
          <option value="">Choose a cat</option>
          {recipients.map((cat) => (
            <option key={cat.id} value={cat.id}>
              {cat.name}
            </option>
          ))}
        </select>

        <label htmlFor={`${ids}-amount`}>Amount</label>
        <div className="amount-field">
          <input
            id={`${ids}-amount`}
            type="text"
            inputMode="numeric"
            autoComplete="off"
            placeholder="0"
            value={amountText}
            onChange={(e) => changeRequest(() => setAmountText(e.target.value))}
          />
          <span className="amount-unit">treats</span>
        </div>
      </fieldset>

      <button type="submit" disabled={sending}>
        {sending ? 'Sending…' : amountPreview ? `Send ${formatTreats(amountPreview)}` : 'Send treats'}
      </button>

      <p
        className={`status status-${status.kind}`}
        role={status.kind === 'error' ? 'alert' : 'status'}
      >
        {status.kind === 'success' || status.kind === 'error' ? status.message : ''}
      </p>
    </form>
  )
}
