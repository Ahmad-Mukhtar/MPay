import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { ApiError, type createCat } from '../api/client'
import { AddCatForm } from '../components/AddCatForm'

type Create = typeof createCat

describe('AddCatForm', () => {
  it('creates the cat with a trimmed name and hands it back', async () => {
    const create = vi.fn<Create>().mockResolvedValue({ id: 9, name: 'Pumpkin', balance: 0 })
    const onCreated = vi.fn()
    render(<AddCatForm onCreated={onCreated} onCancel={vi.fn()} create={create} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), '  Pumpkin  ')
    await user.click(screen.getByRole('button', { name: 'Add cat' }))

    expect(create).toHaveBeenCalledWith('Pumpkin')
    expect(onCreated).toHaveBeenCalledWith({ id: 9, name: 'Pumpkin', balance: 0 })
    expect(screen.getByLabelText('Name')).toHaveValue('')
  })

  it('explains a taken name', async () => {
    const create = vi.fn<Create>().mockRejectedValue(new ApiError(409, 'CAT_NAME_TAKEN', 'taken'))
    render(<AddCatForm onCreated={vi.fn()} onCancel={vi.fn()} create={create} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), 'Luna')
    await user.click(screen.getByRole('button', { name: 'Add cat' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A cat with that name already exists')
  })

  it('asks for a name instead of sending a blank one', async () => {
    const create = vi.fn<Create>()
    render(<AddCatForm onCreated={vi.fn()} onCancel={vi.fn()} create={create} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Name'), '   ')
    await user.click(screen.getByRole('button', { name: 'Add cat' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Give the cat a name.')
    expect(create).not.toHaveBeenCalled()
  })
})
