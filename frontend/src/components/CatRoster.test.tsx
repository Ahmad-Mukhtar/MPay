import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import type { Cat } from '../api/types'
import { CatRoster } from './CatRoster'

const cats: Cat[] = [
  { id: 1, name: 'Luna', balance: 250 },
  { id: 2, name: 'Oliver', balance: 1200 },
]

describe('CatRoster', () => {
  it('lists every cat with its balance and marks the selected one', () => {
    render(<CatRoster cats={cats} selectedId={2} onSelect={vi.fn()} onCreated={vi.fn()} />)

    expect(screen.getByRole('button', { name: /Luna\s*250/ })).toHaveAttribute('aria-pressed', 'false')
    expect(screen.getByRole('button', { name: /Oliver\s*1,200/ })).toHaveAttribute('aria-pressed', 'true')
  })

  it('selects a cat on click', async () => {
    const onSelect = vi.fn()
    render(<CatRoster cats={cats} selectedId={2} onSelect={onSelect} onCreated={vi.fn()} />)

    await userEvent.setup().click(screen.getByRole('button', { name: /Luna/ }))

    expect(onSelect).toHaveBeenCalledWith(1)
  })

  it('still offers to add a cat when there are none', () => {
    render(<CatRoster cats={[]} selectedId={undefined} onSelect={vi.fn()} onCreated={vi.fn()} />)

    expect(screen.queryByRole('list')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add cat' })).toBeInTheDocument()
  })
})
