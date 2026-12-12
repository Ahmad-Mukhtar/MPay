import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, NETWORK_ERROR, type sendTransfer } from '../api/client'
import type { Cat, Transfer } from '../api/types'
import { SendTreatsForm } from '../components/SendTreatsForm'

const luna: Cat = { id: 1, name: 'Luna', balance: 250 }
const oliver: Cat = { id: 2, name: 'Oliver', balance: 100 }
const cats = [luna, oliver]

const completed: Transfer = {
  id: 't1',
  fromCatId: 1,
  toCatId: 2,
  amount: 10,
  status: 'COMPLETED',
  createdAt: '2026-01-01T00:00:00Z',
}

type Send = typeof sendTransfer

function setup(send: Send) {
  let keyCounter = 0
  const onSettled = vi.fn()
  render(
    <SendTreatsForm
      sender={luna}
      cats={cats}
      onSettled={onSettled}
      send={send}
      newIdempotencyKey={() => `key-${++keyCounter}`}
    />,
  )
  return { user: userEvent.setup(), onSettled }
}

async function fillForm(user: ReturnType<typeof userEvent.setup>, amount = '10') {
  await user.click(screen.getByRole('combobox', { name: 'To' }))
  await user.click(screen.getByRole('option', { name: /Oliver/ }))
  await user.clear(screen.getByLabelText('Amount'))
  await user.type(screen.getByLabelText('Amount'), amount)
}

describe('SendTreatsForm', () => {
  it('sends once on double-click and disables the button while in flight', async () => {
    let resolve!: (t: Transfer) => void
    const send = vi.fn<Send>(() => new Promise<Transfer>((r) => (resolve = r)))
    const { user, onSettled } = setup(send)
    await fillForm(user)

    await user.dblClick(screen.getByRole('button', { name: 'Send 10 treats' }))

    expect(send).toHaveBeenCalledTimes(1)
    expect(screen.getByRole('button', { name: 'Sending…' })).toBeDisabled()

    resolve(completed)
    expect(await screen.findByText('Sent 10 treats to Oliver.')).toBeInTheDocument()
    expect(onSettled).toHaveBeenCalledTimes(1)
  })

  it('uses a fresh idempotency key for each new transfer', async () => {
    const send = vi.fn<Send>(async () => completed)
    const { user } = setup(send)

    await fillForm(user)
    await user.click(screen.getByRole('button', { name: 'Send 10 treats' }))
    await fillForm(user)
    await user.click(screen.getByRole('button', { name: 'Send 10 treats' }))

    expect(send.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-2'])
  })

  it('reuses the key when retrying after a network error, so the retry cannot double-send', async () => {
    const send = vi
      .fn<Send>()
      .mockRejectedValueOnce(new ApiError(null, NETWORK_ERROR, 'offline'))
      .mockResolvedValueOnce(completed)
    const { user, onSettled } = setup(send)
    await fillForm(user)

    await user.click(screen.getByRole('button', { name: 'Send 10 treats' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/can't reach meowpay/i)
    expect(onSettled).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Send 10 treats' }))

    expect(send.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-1'])
  })

  it('shows a friendly message for a declined transfer and refreshes history', async () => {
    const send = vi.fn<Send>().mockRejectedValue(new ApiError(422, 'INSUFFICIENT_FUNDS', 'raw'))
    const { user, onSettled } = setup(send)
    await fillForm(user, '999')

    await user.click(screen.getByRole('button', { name: 'Send 999 treats' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Not enough treats in the jar for that.')
    expect(onSettled).toHaveBeenCalledTimes(1)
  })

  it('validates the amount locally without calling the API', async () => {
    const send = vi.fn<Send>()
    const { user } = setup(send)
    await fillForm(user, '1.5')

    await user.click(screen.getByRole('button', { name: 'Send treats' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Enter a whole number of treats greater than zero.')
    expect(send).not.toHaveBeenCalled()
  })
})
