import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import type { Cat } from '../api/types'
import { CatPicker } from '../components/CatPicker'

// 100 cats, the case the dropdown is for, plus two easy-to-find names.
const cats: Cat[] = [
  { id: 1, name: 'Luna', balance: 250 },
  { id: 2, name: 'Lucky', balance: 40 },
  ...Array.from({ length: 98 }, (_, i) => ({ id: i + 3, name: `Cat ${String(i + 3).padStart(3, '0')}`, balance: i })),
]

function Harness({ onSelect = vi.fn(), initial = 1 }: { onSelect?: (id: number) => void; initial?: number | null }) {
  const [selectedId, setSelectedId] = useState<number | null>(initial)
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault()
        onSelect(-1) // marks an unwanted form submit
      }}
    >
      <CatPicker
        label="Cat"
        cats={cats}
        selectedId={selectedId}
        onSelect={(id) => {
          setSelectedId(id)
          onSelect(id)
        }}
      />
    </form>
  )
}

describe('CatPicker', () => {
  it('shows the selected cat and keeps the list closed until asked', () => {
    render(<Harness />)

    expect(screen.getByRole('combobox', { name: 'Cat' })).toHaveValue('Luna')
    expect(screen.getByRole('combobox')).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('narrows 100 cats down as you type and picks one with a click', async () => {
    const onSelect = vi.fn()
    render(<Harness onSelect={onSelect} />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('combobox'))
    expect(screen.getAllByRole('option')).toHaveLength(100)
    await user.type(screen.getByRole('combobox'), 'luc')

    expect(screen.getAllByRole('option')).toHaveLength(1)
    await user.click(screen.getByRole('option', { name: /Lucky/ }))

    expect(onSelect).toHaveBeenCalledWith(2)
    expect(screen.getByRole('combobox')).toHaveValue('Lucky')
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('works from the keyboard, and Enter picks instead of submitting the form', async () => {
    const onSelect = vi.fn()
    render(<Harness onSelect={onSelect} />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('combobox'))
    await user.keyboard('{Escape}')
    await user.keyboard('{ArrowDown}')
    const combobox = screen.getByRole('combobox')
    expect(combobox).toHaveAttribute('aria-activedescendant', screen.getByRole('option', { name: /Luna/ }).id)
    await user.keyboard('{ArrowDown}{Enter}')

    expect(onSelect).toHaveBeenCalledWith(2)
    expect(onSelect).not.toHaveBeenCalledWith(-1)
  })

  it('typing into the closed field searches instead of appending to the selected name', async () => {
    render(<Harness />)
    const user = userEvent.setup()

    // Focus with the caret at the start and nothing selected, as when a field is focused
    // programmatically: this is how the browser check first hit the bug.
    const combobox = screen.getByRole<HTMLInputElement>('combobox')
    combobox.focus()
    combobox.setSelectionRange(0, 0)
    await user.keyboard('luc')

    expect(screen.getByRole('combobox')).toHaveValue('luc')
    expect(screen.getAllByRole('option')).toHaveLength(1)
  })

  it('Escape closes the list and restores the selected name', async () => {
    render(<Harness />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('combobox'))
    await user.type(screen.getByRole('combobox'), 'zzz')
    expect(screen.getByText('No cat named “zzz”')).toBeInTheDocument()
    await user.keyboard('{Escape}')

    expect(screen.getByRole('combobox')).toHaveValue('Luna')
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('shows the placeholder when nothing is selected yet', () => {
    render(<Harness initial={null} />)

    expect(screen.getByRole('combobox')).toHaveValue('')
    expect(screen.getByRole('combobox')).toHaveAttribute('placeholder', 'Choose a cat')
  })
})
