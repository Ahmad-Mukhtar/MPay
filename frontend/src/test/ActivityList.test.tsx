import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ActivityItem } from '../api/types'
import { ActivityList } from '../components/ActivityList'

const items: ActivityItem[] = [
  { type: 'WITHDRAWAL', id: 'w2', fromCatId: 1, fromCatName: 'Luna', amount: 900, status: 'DECLINED', failureCode: 'INSUFFICIENT_FUNDS', createdAt: '2026-01-05T00:00:00Z' },
  { type: 'WITHDRAWAL', id: 'w1', fromCatId: 1, fromCatName: 'Luna', amount: 8, status: 'COMPLETED', createdAt: '2026-01-04T00:00:00Z' },
  { type: 'TOP_UP', id: 'u1', toCatId: 1, toCatName: 'Luna', amount: 30, status: 'COMPLETED', createdAt: '2026-01-03T00:00:00Z' },
  { type: 'TRANSFER', id: 't2', fromCatId: 1, fromCatName: 'Luna', toCatId: 2, toCatName: 'Oliver', amount: 10, status: 'COMPLETED', createdAt: '2026-01-02T00:00:00Z' },
  { type: 'TRANSFER', id: 't1', fromCatId: 2, fromCatName: 'Oliver', toCatId: 1, toCatName: 'Luna', amount: 5, status: 'COMPLETED', createdAt: '2026-01-01T00:00:00Z' },
]

afterEach(() => {
  vi.unstubAllGlobals()
})

function page(count: number, offset = 0): ActivityItem[] {
  return Array.from({ length: count }, (_, i) => ({
    type: 'TOP_UP' as const,
    id: `p${offset + i}`,
    toCatId: 1,
    toCatName: 'Luna',
    amount: 1,
    status: 'COMPLETED' as const,
    createdAt: '2026-01-01T00:00:00Z',
  }))
}

describe('ActivityList', () => {
  it('names the cats in every entry', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => Response.json(items)),
    )

    render(<ActivityList catId={1} refreshToken={0} />)

    const rows = await screen.findAllByRole('listitem')
    expect(rows.map((row) => row.textContent)).toEqual([
      expect.stringContaining("Taken out of Luna's jarDeclined: not enough treats900 treats"),
      expect.stringContaining("Taken out of Luna's jar−8 treats"),
      expect.stringContaining("Added to Luna's jar+30 treats"),
      expect.stringContaining('Sent from Luna to Oliver−10 treats'),
      expect.stringContaining('Sent from Oliver to Luna+5 treats'),
    ])
  })

  it('marks treats taken out in the danger colour, and only those', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => Response.json(items)),
    )

    render(<ActivityList catId={1} refreshToken={0} />)

    const rows = await screen.findAllByRole('listitem')
    const amount = (row: HTMLElement) => within(row).getByText(/treats$/)
    expect(amount(rows[1])).toHaveClass('is-withdrawal')
    expect(amount(rows[2])).toHaveClass('is-credit')
    expect(amount(rows[2])).not.toHaveClass('is-withdrawal')
    expect(amount(rows[3])).not.toHaveClass('is-withdrawal')
  })

  it('keeps entries in their own scroll area and loads older ones on request', async () => {
    const fetch = vi.fn(async (url: string) => {
      const limit = Number(new URL(url, 'http://x').searchParams.get('limit'))
      return Response.json(limit === 20 ? page(20) : page(25))
    })
    vi.stubGlobal('fetch', fetch)
    render(<ActivityList catId={1} refreshToken={0} />)
    const user = userEvent.setup()

    const region = await screen.findByRole('region', {
      name: 'Activity entries',
    })
    expect(within(region).getAllByRole('listitem')).toHaveLength(20)
    await user.click(screen.getByRole('button', { name: 'Show older history' }))

    expect(await within(region).findAllByRole('listitem')).toHaveLength(25)
    expect(fetch.mock.lastCall?.[0]).toContain('limit=40')
    // 25 of 40 asked for: that is everything, so there is nothing older to offer.
    expect(screen.queryByRole('button', { name: /show older/i })).not.toBeInTheDocument()
  })

  it('offers no "show older" when the first page is not full', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async () => Response.json(items)),
    )

    render(<ActivityList catId={1} refreshToken={0} />)

    await screen.findAllByRole('listitem')
    expect(screen.queryByRole('button', { name: /show older/i })).not.toBeInTheDocument()
  })
})
