import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, NETWORK_ERROR, type topUp } from '../api/client'
import type { Cat, TopUp } from '../api/types'
import { AddTreatsForm } from '../components/AddTreatsForm'

const shadow: Cat = { id: 5, name: 'Shadow', balance: 0 }
const added: TopUp = { id: 'u1', catId: 5, amount: 40, createdAt: '2026-01-01T00:00:00Z' }

type Add = typeof topUp

function setup(add: Add) {
  let keyCounter = 0
  const onSettled = vi.fn()
  render(<AddTreatsForm cat={shadow} onSettled={onSettled} add={add} newIdempotencyKey={() => `key-${++keyCounter}`} />)
  return { user: userEvent.setup(), onSettled }
}

async function typeAmount(user: ReturnType<typeof userEvent.setup>, amount: string) {
  const input = screen.getByLabelText('Treats to add to Shadow')
  await user.clear(input)
  await user.type(input, amount)
}

describe('AddTreatsForm', () => {
  it('adds treats and reports success', async () => {
    const add = vi.fn<Add>().mockResolvedValue(added)
    const { user, onSettled } = setup(add)

    await typeAmount(user, '40')
    await user.click(screen.getByRole('button', { name: 'Add 40 treats' }))

    expect(add).toHaveBeenCalledWith(5, 40, 'key-1')
    expect(await screen.findByText('Added 40 treats to Shadow.')).toBeInTheDocument()
    expect(onSettled).toHaveBeenCalledOnce()
  })

  it('reuses the key when retrying after a network error, so treats are added once', async () => {
    const add = vi
      .fn<Add>()
      .mockRejectedValueOnce(new ApiError(null, NETWORK_ERROR, 'down'))
      .mockResolvedValueOnce(added)
    const { user } = setup(add)

    await typeAmount(user, '40')
    await user.click(screen.getByRole('button', { name: 'Add 40 treats' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/can't reach meowpay/i)
    await user.click(screen.getByRole('button', { name: 'Add 40 treats' }))

    expect(add.mock.calls.map((call) => call[2])).toEqual(['key-1', 'key-1'])
  })

  it('uses a new key once the amount changes', async () => {
    const add = vi.fn<Add>().mockRejectedValueOnce(new ApiError(502, undefined, 'bad gateway')).mockResolvedValueOnce(added)
    const { user } = setup(add)

    await typeAmount(user, '40')
    await user.click(screen.getByRole('button', { name: 'Add 40 treats' }))
    await screen.findByRole('alert')
    await typeAmount(user, '41')
    await user.click(screen.getByRole('button', { name: 'Add 41 treats' }))

    expect(add.mock.calls.map((call) => call[2])).toEqual(['key-1', 'key-2'])
  })

  it.each(['0', '1.5', '1000001'])('rejects %s without calling the server', async (amount) => {
    const add = vi.fn<Add>()
    const { user } = setup(add)

    await typeAmount(user, amount)
    await user.click(screen.getByRole('button', { name: /add/i }))

    expect(screen.getByRole('alert')).toHaveTextContent('from 1 to 1,000,000')
    expect(add).not.toHaveBeenCalled()
  })
})
