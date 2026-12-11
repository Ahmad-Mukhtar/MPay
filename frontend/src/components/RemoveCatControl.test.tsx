import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, NETWORK_ERROR, type deleteCat, type withdraw } from '../api/client'
import type { Cat, Withdrawal } from '../api/types'
import { RemoveCatControl } from './RemoveCatControl'

type Remove = typeof deleteCat
type TakeOut = typeof withdraw

const emptyCat: Cat = { id: 3, name: 'Ghost', balance: 0 }
const fullCat: Cat = { id: 3, name: 'Ghost', balance: 60 }
const tookOut: Withdrawal = { id: 'w1', catId: 3, amount: 60, status: 'COMPLETED', createdAt: '2026-01-01T00:00:00Z' }

function setup(cat: Cat, overrides: { remove?: Remove; takeOut?: TakeOut } = {}) {
  const onRemoved = vi.fn()
  const onSettled = vi.fn()
  let keyCounter = 0
  const view = render(
    <RemoveCatControl
      cat={cat}
      onRemoved={onRemoved}
      onSettled={onSettled}
      remove={overrides.remove}
      takeOut={overrides.takeOut}
      newIdempotencyKey={() => `key-${++keyCounter}`}
    />,
  )
  const rerender = (next: Cat) =>
    view.rerender(
      <RemoveCatControl
        cat={next}
        onRemoved={onRemoved}
        onSettled={onSettled}
        remove={overrides.remove}
        takeOut={overrides.takeOut}
        newIdempotencyKey={() => `key-${++keyCounter}`}
      />,
    )
  return { user: userEvent.setup(), onRemoved, onSettled, rerender }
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

  it('offers to take all treats out first, then to remove', async () => {
    const takeOut = vi.fn<TakeOut>().mockResolvedValue(tookOut)
    const remove = vi.fn<Remove>().mockResolvedValue()
    const { user, onSettled, rerender } = setup(fullCat, { takeOut, remove })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    expect(screen.getByText(/still has 60 treats/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Take out all 60 treats' }))

    expect(takeOut).toHaveBeenCalledWith(3, 60, 'key-1')
    expect(onSettled).toHaveBeenCalledOnce()
    rerender(emptyCat) // the page reloads the cat with its new balance
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    expect(remove).toHaveBeenCalledWith(3)
  })

  it('reuses the key when retrying a take-out with an unknown outcome', async () => {
    const takeOut = vi
      .fn<TakeOut>()
      .mockRejectedValueOnce(new ApiError(null, NETWORK_ERROR, 'down'))
      .mockResolvedValueOnce(tookOut)
    const { user } = setup(fullCat, { takeOut })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Take out all 60 treats' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/can't reach meowpay/i)
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Take out all 60 treats' }))

    expect(takeOut.mock.calls.map((call) => call[2])).toEqual(['key-1', 'key-1'])
  })

  it('uses a new key once the balance has changed', async () => {
    const takeOut = vi
      .fn<TakeOut>()
      .mockRejectedValueOnce(new ApiError(503, undefined, 'unavailable'))
      .mockResolvedValueOnce(tookOut)
    const { user, rerender } = setup(fullCat, { takeOut })

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Take out all 60 treats' }))
    await screen.findByRole('alert')
    rerender({ ...fullCat, balance: 70 })
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Take out all 70 treats' }))

    expect(takeOut.mock.calls.map((call) => [call[1], call[2]])).toEqual([
      [60, 'key-1'],
      [70, 'key-2'],
    ])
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
