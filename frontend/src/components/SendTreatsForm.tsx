import { useId, useState, type FormEvent } from 'react'
import { sendTransfer } from '../api/client'
import { friendlyMessage } from '../api/errorMessages'
import type { Cat } from '../api/types'
import { formatTreats, parseAmount } from '../lib/treats'
import { newIdempotencyKey as randomKey } from '../lib/idempotencyKey'
import { useIdempotentSubmit } from '../lib/useIdempotentSubmit'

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
  newIdempotencyKey = randomKey,
}: Props) {
  const [recipientId, setRecipientId] = useState('')
  const [amountText, setAmountText] = useState('')
  const [status, setStatus] = useState<Status>({ kind: 'idle' })
  const { submit, forgetKey } = useIdempotentSubmit(newIdempotencyKey)
  const ids = useId()

  const recipients = cats.filter((cat) => cat.id !== sender.id)

  function changeRequest(update: () => void) {
    forgetKey()
    update()
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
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

    setStatus({ kind: 'sending' })
    const result = await submit((key) => send({ fromCatId: sender.id, toCatId: recipient.id, amount }, key))
    if (result.kind === 'busy') {
      return
    }
    if (result.kind === 'done') {
      setAmountText('')
      setStatus({ kind: 'success', message: `Sent ${formatTreats(amount)} to ${recipient.name}.` })
      onSettled()
      return
    }
    if (!result.outcomeUnknown) {
      onSettled()
    }
    setStatus({ kind: 'error', message: friendlyMessage(result.error) })
  }

  const sending = status.kind === 'sending'
  const amountPreview = parseAmount(amountText)

  return (
    <form className="send-form" onSubmit={handleSubmit} noValidate>
      <h2>Send treats</h2>
      {recipients.length === 0 && <p className="muted hint">Add another cat to send treats to.</p>}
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
