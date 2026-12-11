import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, NETWORK_ERROR, sendTransfer } from './client'

function mockFetch(impl: () => Promise<Response>) {
  const fetchMock = vi.fn(impl)
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const body = { fromCatId: 1, toCatId: 2, amount: 10 }

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('sendTransfer', () => {
  it('sends the idempotency key as a header', async () => {
    const fetchMock = mockFetch(async () => Response.json({ id: 't1' }, { status: 201 }))

    await sendTransfer(body, 'key-123')

    const init = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(init[0]).toBe('/api/transfers')
    expect((init[1].headers as Record<string, string>)['Idempotency-Key']).toBe('key-123')
  })

  it('turns a problem-details response into an ApiError with its code', async () => {
    mockFetch(async () =>
      Response.json({ status: 422, code: 'INSUFFICIENT_FUNDS', detail: 'Not enough' }, { status: 422 }),
    )

    const error = await sendTransfer(body, 'k').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ status: 422, code: 'INSUFFICIENT_FUNDS', outcomeUnknown: false })
  })

  it('marks a network failure as an unknown outcome', async () => {
    mockFetch(async () => {
      throw new TypeError('Failed to fetch')
    })

    const error = await sendTransfer(body, 'k').catch((e: unknown) => e)

    expect(error).toMatchObject({ status: null, code: NETWORK_ERROR, outcomeUnknown: true })
  })

  it('marks a 5xx without a JSON body as an unknown outcome', async () => {
    mockFetch(async () => new Response('Bad gateway', { status: 502 }))

    const error = await sendTransfer(body, 'k').catch((e: unknown) => e)

    expect(error).toMatchObject({ status: 502, code: undefined, outcomeUnknown: true })
  })
})
