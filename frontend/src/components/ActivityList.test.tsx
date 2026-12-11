import { render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ActivityItem } from '../api/types'
import { ActivityList } from './ActivityList'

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

describe('ActivityList', () => {
  it('shows withdrawals, top-ups, sent and received treats', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => Response.json(items)))

    render(<ActivityList catId={1} refreshToken={0} />)

    const rows = await screen.findAllByRole('listitem')
    expect(rows.map((row) => row.textContent)).toEqual([
      expect.stringContaining('Treats taken outDeclined: not enough treats900 treats'),
      expect.stringContaining('Treats taken out−8 treats'),
      expect.stringContaining('Treats added+30 treats'),
      expect.stringContaining('Sent to Oliver−10 treats'),
      expect.stringContaining('From Oliver+5 treats'),
    ])
  })
})
