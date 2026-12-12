import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from '../App'
import type { Cat } from '../api/types'

const cats: Cat[] = [
  { id: 1, name: 'Luna', balance: 250 },
  { id: 2, name: 'Oliver', balance: 100 },
  { id: 3, name: 'Shadow', balance: 50 },
]

afterEach(() => {
  vi.unstubAllGlobals()
})

async function pick(user: ReturnType<typeof userEvent.setup>, name: string) {
  await user.click(screen.getByRole('combobox', { name: 'Cat' }))
  await user.click(screen.getByRole('option', { name: new RegExp(name) }))
}

describe('App', () => {
  it('shows exactly one set of actions and one activity panel however often the cat changes', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => Response.json(url.includes('/activity') ? [] : cats)),
    )
    render(<App />)
    const user = userEvent.setup()
    await screen.findByRole('combobox', { name: 'Cat' })

    await pick(user, 'Oliver')
    await pick(user, 'Shadow')
    await pick(user, 'Luna')
    await pick(user, 'Oliver')

    expect(await screen.findByRole('tablist', { name: 'What Oliver can do' })).toBeInTheDocument()
    expect(screen.getAllByRole('tablist')).toHaveLength(1)
    expect(screen.getAllByRole('heading', { name: 'Recent History' })).toHaveLength(1)
  })
})
