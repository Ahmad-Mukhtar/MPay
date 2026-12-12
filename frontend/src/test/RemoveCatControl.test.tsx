import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, NETWORK_ERROR, type deleteCat, type sendTransfer } from '../api/client'
import type { Cat, Transfer } from '../api/types'
import { RemoveCatControl } from '../components/RemoveCatControl'

type Remove = typeof deleteCat
type Send = typeof sendTransfer

const emptyCat: Cat = { id: 3, name: 'Ghost', balance: 0 }
const fullCat: Cat = { id: 3, name: 'Ghost', balance: 60 }
const luna: Cat = { id: 1, name: 'Luna', balance: 250 }
const oliver: Cat = { id: 2, name: 'Oliver', balance: 100 }
const sent: Transfer = {
  id: 't1',
  fromCatId: 3,
  toCatId: 1,
  amount: 60,
  status: 'COMPLETED',
  createdAt: '2026-01-01T00:00:00Z',
}

function setup(cat: Cat, overrides: { remove?: Remove; send?: Send; cats?: Cat[] } = {}) {
  const onRemoved = vi.fn()
  const onSettled = vi.fn()
  let keyCounter = 0
  const element = (current: Cat) => (
    <RemoveCatControl
      cat={current}
      cats={overrides.cats ?? [luna, oliver, current]}
      onRemoved={onRemoved}
      onSettled={onSettled}
      remove={overrides.remove}
      send={overrides.send}
      newIdempotencyKey={() => `key-${++keyCounter}`}
    />
  )
  const view = render(element(cat))
  return { user: userEvent.setup(), onRemoved, onSettled, rerender: (next: Cat) => view.rerender(element(next)) }
}

async function giveTo(user: ReturnType<typeof userEvent.setup>, name: string) {
  await user.click(screen.getByRole('combobox', { name: 'Give treats to' }))
  await user.click(screen.getByRole('option', { name: new RegExp(name) }))
}

describe('RemoveCatControl', () => {
  it('asks for confirmation before removing an empty cat', async () => {
    const remove = vi.fn<Remove>().mockResolvedValue()
    const { user, onRemoved } = setup(emptyCat, { remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    expect(remove).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))

    expect(remove).toHaveBeenCalledWith(3)
    expect(onRemoved).toHaveBeenCalledOnce()
  })

  it('can be cancelled', async () => {
    const remove = vi.fn<Remove>()
    const { user } = setup(emptyCat, { remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Keep Ghost' }))

    expect(screen.getByRole('button', { name: 'Remove Ghost' })).toBeInTheDocument()
    expect(remove).not.toHaveBeenCalled()
  })

  it('sends the treats to the chosen cat, then removes the cat', async () => {
    const send = vi.fn<Send>().mockResolvedValue(sent)
    const remove = vi.fn<Remove>().mockResolvedValue()
    const { user, onRemoved } = setup(fullCat, { send, remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    expect(screen.getByText(/still has 60 treats/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' })).toBeDisabled()
    await giveTo(user, 'Luna')
    await user.click(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' }))

    expect(send).toHaveBeenCalledWith({ fromCatId: 3, toCatId: 1, amount: 60 }, 'key-1')
    expect(remove).toHaveBeenCalledWith(3)
    expect(send.mock.invocationCallOrder[0]).toBeLessThan(remove.mock.invocationCallOrder[0])
    expect(onRemoved).toHaveBeenCalledOnce()
  })

  it('offers no take-out: the cat being removed is not a recipient', async () => {
    const { user } = setup(fullCat)

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('combobox', { name: 'Give treats to' }))

    expect(screen.queryByRole('button', { name: /take out/i })).not.toBeInTheDocument()
    expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
      'Luna250 treats',
      'Oliver100 treats',
    ])
  })

  it('explains that the only cat cannot give its treats away', async () => {
    const { user } = setup(fullCat, { cats: [fullCat] })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))

    expect(screen.getByText(/is your only cat/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /send/i })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Keep Ghost' })).toBeInTheDocument()
  })

  it('keeps the cat and reuses the key when the transfer outcome is unknown', async () => {
    const send = vi
      .fn<Send>()
      .mockRejectedValueOnce(new ApiError(null, NETWORK_ERROR, 'down'))
      .mockResolvedValueOnce(sent)
    const remove = vi.fn<Remove>().mockResolvedValue()
    const { user, onSettled } = setup(fullCat, { send, remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await giveTo(user, 'Luna')
    await user.click(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/can't reach meowpay/i)
    expect(remove).not.toHaveBeenCalled()
    expect(onSettled).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' }))

    expect(send.mock.calls.map((call) => call[1])).toEqual(['key-1', 'key-1'])
    expect(remove).toHaveBeenCalledWith(3)
  })

  it('uses a new key once the recipient or the balance has changed', async () => {
    const send = vi
      .fn<Send>()
      .mockRejectedValueOnce(new ApiError(503, undefined, 'unavailable'))
      .mockRejectedValueOnce(new ApiError(503, undefined, 'unavailable'))
      .mockResolvedValueOnce(sent)
    const remove = vi.fn<Remove>().mockResolvedValue()
    const { user, rerender } = setup(fullCat, { send, remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await giveTo(user, 'Luna')
    await user.click(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' }))
    await screen.findByRole('alert')
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await giveTo(user, 'Oliver')
    await user.click(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' }))
    await screen.findByRole('alert')
    rerender({ ...fullCat, balance: 70 })
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Send 70 treats and remove Ghost' }))

    expect(send.mock.calls.map(([body, key]) => [body.toCatId, body.amount, key])).toEqual([
      [1, 60, 'key-1'],
      [2, 60, 'key-2'],
      [2, 70, 'key-3'],
    ])
  })

  it('does not remove the cat when the transfer is declined', async () => {
    const send = vi.fn<Send>().mockRejectedValue(new ApiError(422, 'INSUFFICIENT_FUNDS', 'not enough'))
    const remove = vi.fn<Remove>()
    const { user, onSettled } = setup(fullCat, { send, remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await giveTo(user, 'Luna')
    await user.click(screen.getByRole('button', { name: 'Send 60 treats and remove Ghost' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Not enough treats')
    expect(remove).not.toHaveBeenCalled()
    expect(onSettled).toHaveBeenCalledOnce()
  })

  it('shows the server refusal if treats arrived in the meantime', async () => {
    const remove = vi.fn<Remove>().mockRejectedValue(new ApiError(409, 'CAT_HAS_BALANCE', 'has 5'))
    const { user, onRemoved, onSettled } = setup(emptyCat, { remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('still has treats')
    expect(onRemoved).not.toHaveBeenCalled()
    expect(onSettled).toHaveBeenCalledOnce()
  })
})
