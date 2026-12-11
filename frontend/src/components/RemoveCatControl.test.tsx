import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, type deleteCat } from '../api/client'
import type { Cat } from '../api/types'
import { RemoveCatControl } from './RemoveCatControl'

type Remove = typeof deleteCat

const emptyCat: Cat = { id: 3, name: 'Ghost', balance: 0 }

describe('RemoveCatControl', () => {
  it('asks for confirmation before removing', async () => {
    const remove = vi.fn<Remove>().mockResolvedValue()
    const onRemoved = vi.fn()
    render(<RemoveCatControl cat={emptyCat} onRemoved={onRemoved} remove={remove} />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    expect(remove).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))

    expect(remove).toHaveBeenCalledWith(3)
    expect(onRemoved).toHaveBeenCalledOnce()
  })

  it('can be cancelled', async () => {
    const remove = vi.fn<Remove>()
    render(<RemoveCatControl cat={emptyCat} onRemoved={vi.fn()} remove={remove} />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Keep Ghost' }))

    expect(screen.getByRole('button', { name: 'Remove Ghost' })).toBeInTheDocument()
    expect(remove).not.toHaveBeenCalled()
  })

  it('offers no remove button while the cat still has treats', () => {
    render(<RemoveCatControl cat={{ ...emptyCat, balance: 5 }} onRemoved={vi.fn()} />)

    expect(screen.queryByRole('button')).not.toBeInTheDocument()
    expect(screen.getByText(/first send away all their treats/)).toBeInTheDocument()
  })

  it('shows the server refusal if treats arrived in the meantime', async () => {
    const remove = vi.fn<Remove>().mockRejectedValue(new ApiError(409, 'CAT_HAS_BALANCE', 'has 5'))
    const onRemoved = vi.fn()
    render(<RemoveCatControl cat={emptyCat} onRemoved={onRemoved} remove={remove} />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))
    await user.click(screen.getByRole('button', { name: 'Remove Ghost' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('still has treats')
    expect(onRemoved).not.toHaveBeenCalled()
  })
})
