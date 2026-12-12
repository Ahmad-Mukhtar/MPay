import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { ActionTabs } from '../components/ActionTabs'

const tabs = [
  { id: 'send', label: 'Send', content: <input aria-label="send field" /> },
  { id: 'add', label: 'Add treats', content: <p>add panel</p> },
  { id: 'take-out', label: 'Take out', content: <p>take-out panel</p> },
]

describe('ActionTabs', () => {
  it('shows the first tab and switches on click', async () => {
    render(<ActionTabs label="Actions" tabs={tabs} />)
    const user = userEvent.setup()

    expect(screen.getByRole('tab', { name: 'Send' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tabpanel')).toHaveAccessibleName('Send')

    await user.click(screen.getByRole('tab', { name: 'Take out' }))

    expect(screen.getByRole('tabpanel')).toHaveTextContent('take-out panel')
  })

  it('keeps hidden panels mounted, so form state (and a pending retry key) survives', async () => {
    render(<ActionTabs label="Actions" tabs={tabs} />)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('send field'), '42')
    await user.click(screen.getByRole('tab', { name: 'Add treats' }))
    await user.click(screen.getByRole('tab', { name: 'Send' }))

    expect(screen.getByLabelText('send field')).toHaveValue('42')
  })

  it('moves between tabs with the arrow keys, wrapping around', async () => {
    render(<ActionTabs label="Actions" tabs={tabs} />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('tab', { name: 'Send' }))
    await user.keyboard('{ArrowLeft}')

    expect(screen.getByRole('tab', { name: 'Take out' })).toHaveFocus()
    expect(screen.getByRole('tab', { name: 'Take out' })).toHaveAttribute('aria-selected', 'true')
    await user.keyboard('{Home}')
    expect(screen.getByRole('tab', { name: 'Send' })).toHaveFocus()
  })
})
