import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { twobingoApi } from '../api'
import { guestSession } from '../guestSession'

function mockResponse(status, text) {
  global.fetch = vi.fn().mockResolvedValue({
    ok: status >= 200 && status < 300,
    status,
    text: () => Promise.resolve(text),
    json: () => Promise.resolve(JSON.parse(text)),
  })
}

describe('twobingoApi and the guest token (review P1-1)', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('forgets a guest token that the server does not know any more', async () => {
    guestSession.save('old-guest', 'Toto')
    mockResponse(401, 'Invalid token')

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow('Invalid token')

    expect(guestSession.getToken()).toBeNull()
    expect(fetch.mock.calls[0][1].headers.Authorization).toBe('Bearer old-guest')
  })

  it('keeps a valid guest token when the action needs an account', async () => {
    guestSession.save('guest-1', 'Toto')
    mockResponse(401, 'This action needs an account')

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    expect(guestSession.getToken()).toBe('guest-1')
  })

  it('keeps the guest token when the account token is refused', async () => {
    guestSession.save('guest-1', 'Toto')
    localStorage.setItem('connectionToken', 'expired-account-token')
    mockResponse(401, 'Invalid token')

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    expect(guestSession.getToken()).toBe('guest-1')
  })

  it('keeps the guest token on other errors', async () => {
    guestSession.save('guest-1', 'Toto')
    mockResponse(500, 'Server error')

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    expect(guestSession.getToken()).toBe('guest-1')
  })
})
