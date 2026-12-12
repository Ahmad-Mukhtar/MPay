import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, NETWORK_ERROR, type withdraw } from '../api/client'
import type { Cat, Withdrawal } from '../api/types'
import { TakeOutTreatsForm } from '../components/TakeOutTreatsForm'

type TakeOut = typeof withdraw

const luna: Cat = { id: 1, name: 'Luna', balance: 250 }
const tookOut: Withdrawal = { id: 'w1', catId: 1, amount: 30, status: 'COMPLETED', createdAt: '2026-01-01T00:00:00Z' }

function setup(takeOut: TakeOut) {
  let keyCounter = 0
  const onSettled = vi.fn()
  render(
    <TakeOutTreatsForm cat={luna} onSettled={onSettled} takeOut={takeOut} newIdempotencyKey={() => `key-${++keyCounter}`} />,
  )
  return { user: userEvent.setup(), onSettled }
}

const amountInput = () => screen.getByLabelText("Treats to take out of Luna's jar")

describe('TakeOutTreatsForm', () => {
  it('takes treats out and reports success', async () => {
    const takeOut = vi.fn<TakeOut>().mockResolvedValue(tookOut)
    const { user, onSettled } = setup(takeOut)

    await user.type(amountInput(), '30')
    await user.click(screen.getByRole('button', { name: 'Take out 30 treats' }))

    expect(takeOut).toHaveBeenCalledWith(1, 30, 'key-1')
    expect(await screen.findByText("Took 30 treats out of Luna's jar.")).toBeInTheDocument()
    expect(onSettled).toHaveBeenCalledOnce()
  })

  it('explains a declined overdraw and refreshes, since the decline is recorded', async () => {
    const takeOut = vi.fn<TakeOut>().mockRejectedValue(new ApiError(422, 'INSUFFICIENT_FUNDS', 'no'))
    const { user, onSettled } = setup(takeOut)

    await user.type(amountInput(), '999')
    await user.click(screen.getByRole('button', { name: 'Take out 999 treats' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/not enough treats/i)
    expect(onSettled).toHaveBeenCalledOnce()
  })

  it('reuses the key on retry after a network error', async () => {
    const takeOut = vi
      .fn<TakeOut>()
      .mockRejectedValueOnce(new ApiError(null, NETWORK_ERROR, 'down'))
      .mockResolvedValueOnce(tookOut)
    const { user, onSettled } = setup(takeOut)

    await user.type(amountInput(), '30')
    await user.click(screen.getByRole('button', { name: 'Take out 30 treats' }))
    await screen.findByRole('alert')
    expect(onSettled).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Take out 30 treats' }))

    expect(takeOut.mock.calls.map((call) => call[2])).toEqual(['key-1', 'key-1'])
  })

  it('does not cap the amount at the balance shown, the server decides', async () => {
    const takeOut = vi.fn<TakeOut>().mockResolvedValue(tookOut)
    const { user } = setup(takeOut)

    await user.type(amountInput(), '5000000')
    await user.click(screen.getByRole('button', { name: 'Take out 5,000,000 treats' }))

    expect(takeOut).toHaveBeenCalledWith(1, 5_000_000, 'key-1')
  })
})
