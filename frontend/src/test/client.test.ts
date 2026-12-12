import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, deleteCat, getActivity, NETWORK_ERROR, sendTransfer, topUp, withdraw } from '../api/client'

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

describe('topUp', () => {
  it('posts the amount to the cat with the idempotency key', async () => {
    const fetchMock = mockFetch(async () => Response.json({ id: 'u1', catId: 3, amount: 50 }, { status: 201 }))

    await topUp(3, 50, 'top-key')

    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/cats/3/top-ups')
    expect(init.body).toBe('{"amount":50}')
    expect((init.headers as Record<string, string>)['Idempotency-Key']).toBe('top-key')
  })
})

describe('deleteCat', () => {
  it('resolves on 204 No Content without parsing a body', async () => {
    const fetchMock = mockFetch(async () => new Response(null, { status: 204 }))

    await expect(deleteCat(7)).resolves.toBeUndefined()

    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/cats/7')
    expect(init.method).toBe('DELETE')
  })

  it('surfaces CAT_HAS_BALANCE as a definite (known) outcome', async () => {
    mockFetch(async () => Response.json({ status: 409, code: 'CAT_HAS_BALANCE' }, { status: 409 }))

    const error = await deleteCat(7).catch((e: unknown) => e)

    expect(error).toMatchObject({ status: 409, code: 'CAT_HAS_BALANCE', outcomeUnknown: false })
  })
})

describe('getActivity', () => {
  it('asks for the activity feed with a limit', async () => {
    const fetchMock = mockFetch(async () => Response.json([]))

    await getActivity(4, 20)

    const [url] = fetchMock.mock.calls[0] as unknown as [string]
    expect(url).toBe('/api/cats/4/activity?limit=20')
  })
})

describe('withdraw', () => {
  it('posts the amount to the cat with the idempotency key', async () => {
    const fetchMock = mockFetch(async () => Response.json({ id: 'w1' }, { status: 201 }))

    await withdraw(3, 25, 'out-key')

    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit]
    expect(url).toBe('/api/cats/3/withdrawals')
    expect(init.body).toBe('{"amount":25}')
    expect((init.headers as Record<string, string>)['Idempotency-Key']).toBe('out-key')
  })

  it('surfaces a recorded decline as a known outcome', async () => {
    mockFetch(async () => Response.json({ status: 422, code: 'INSUFFICIENT_FUNDS' }, { status: 422 }))

    const error = await withdraw(3, 9999, 'k').catch((e: unknown) => e)

    expect(error).toMatchObject({ status: 422, code: 'INSUFFICIENT_FUNDS', outcomeUnknown: false })
  })
})
