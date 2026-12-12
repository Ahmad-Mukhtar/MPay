import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { AddCatDialog } from '../components/AddCatDialog'

function Harness({ onCreated = vi.fn() }: { onCreated?: () => void }) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <button type="button" onClick={() => setOpen(true)}>
        Add a cat
      </button>
      <AddCatDialog open={open} onClose={() => setOpen(false)} onCreated={onCreated} />
    </>
  )
}

const dialog = () => screen.getByRole('dialog', { hidden: true })

describe('AddCatDialog', () => {
  it('opens as a modal with the add-cat form, and Cancel closes it', async () => {
    render(<Harness />)
    const user = userEvent.setup()
    expect(dialog()).not.toHaveAttribute('open')

    await user.click(screen.getByRole('button', { name: 'Add a cat' }))
    expect(dialog()).toHaveAttribute('open')
    expect(screen.getByRole('dialog', { name: 'Add a cat' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(dialog()).not.toHaveAttribute('open')
    expect(screen.queryByLabelText('Name')).not.toBeInTheDocument()
  })

  it('closes when the browser closes it (Escape), and reopens with an empty name', async () => {
    render(<Harness />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Add a cat' }))
    await user.type(screen.getByLabelText('Name'), 'Biscuit')
    // Escape on a modal dialog makes the browser close it and fire "close".
    fireEvent(dialog(), new Event('close'))
    expect(screen.queryByLabelText('Name')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add a cat' }))
    expect(screen.getByLabelText('Name')).toHaveValue('')
  })

  it('previews the new cat on a collar tag as the name is typed', async () => {
    render(<Harness />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Add a cat' }))
    await user.type(screen.getByLabelText('Name'), 'Biscuit')

    expect(dialog().querySelector('.tag-name')).toHaveTextContent('Biscuit')
  })
})
