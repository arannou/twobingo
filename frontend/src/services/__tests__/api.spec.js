import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { twobingoApi } from '../api'
import { guestSession } from '../guestSession'

const INVALID_TOKEN_BODY = JSON.stringify({ code: 'E001-invalid-token', message: 'Invalid token' })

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
    mockResponse(401, INVALID_TOKEN_BODY)

    await expect(twobingoApi.getGridsForUser()).rejects.toMatchObject({ code: 'E001-invalid-token', status: 401 })

    expect(guestSession.getToken()).toBeNull()
    expect(fetch.mock.calls[0][1].headers.Authorization).toBe('Bearer old-guest')
  })

  it('keeps a valid guest token when the action needs an account', async () => {
    guestSession.save('guest-1', 'Toto')
    mockResponse(401, JSON.stringify({ code: 'E002-account-required', message: 'This action needs an account' }))

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    expect(guestSession.getToken()).toBe('guest-1')
  })

  it('keeps the guest token when the account token is refused', async () => {
    guestSession.save('guest-1', 'Toto')
    localStorage.setItem('connectionToken', 'expired-account-token')
    mockResponse(401, INVALID_TOKEN_BODY)

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    expect(guestSession.getToken()).toBe('guest-1')
  })

  it('keeps the guest token on other errors', async () => {
    guestSession.save('guest-1', 'Toto')
    mockResponse(500, 'Server error')

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    expect(guestSession.getToken()).toBe('guest-1')
  })

  it('keeps the guest token when the old plain text answer is received', async () => {
    guestSession.save('guest-1', 'Toto')
    mockResponse(401, 'Invalid token')

    await expect(twobingoApi.getGridsForUser()).rejects.toThrow('Failed to fetch grids: Invalid token')

    expect(guestSession.getToken()).toBe('guest-1')
  })
})

describe('twobingoApi and an expired account token (TB-24)', () => {
  beforeEach(() => {
    localStorage.clear()
    localStorage.setItem('connectionToken', 'account-1')
    vi.spyOn(console, 'error').mockImplementation(() => {})
    // validateToken checks the health first: keep its result out of this test
    vi.spyOn(twobingoApi, 'healthCheck').mockResolvedValue(true)
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  const requests = [
    ['getGridsForUser', () => twobingoApi.getGridsForUser()],
    ['createGrid', () => twobingoApi.createGrid({ name: 'x' })],
    ['updateGrid', () => twobingoApi.updateGrid(1, { name: 'x' })],
    ['validateToken', () => twobingoApi.validateToken('account-1')],
  ]

  describe.each(requests)('%s', (_name, send) => {
    it('forgets the token on E001', async () => {
      mockResponse(401, INVALID_TOKEN_BODY)

      await expect(send()).rejects.toMatchObject({ code: 'E001-invalid-token' })

      expect(localStorage.getItem('connectionToken')).toBeNull()
    })

    it('keeps a newer token stored while the request was running', async () => {
      global.fetch = vi.fn().mockImplementation(async () => {
        localStorage.setItem('connectionToken', 'account-2')
        return { ok: false, status: 401, text: () => Promise.resolve(INVALID_TOKEN_BODY) }
      })

      await expect(send()).rejects.toMatchObject({ code: 'E001-invalid-token' })

      expect(localStorage.getItem('connectionToken')).toBe('account-2')
    })

    it('keeps the token on a server error, another code or a network error', async () => {
      mockResponse(500, JSON.stringify({ code: 'E000-internal-error', message: 'x' }))
      await expect(send()).rejects.toMatchObject({ status: 500 })
      mockResponse(403, JSON.stringify({ code: 'E014-creator-only', message: 'x' }))
      await expect(send()).rejects.toMatchObject({ status: 403 })
      global.fetch = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'))
      await expect(send()).rejects.toThrow('Failed to fetch')

      expect(localStorage.getItem('connectionToken')).toBe('account-1')
    })
  })

  it('sends the guest token after the account token was forgotten', async () => {
    guestSession.save('guest-1', 'Toto')
    mockResponse(401, INVALID_TOKEN_BODY)
    await expect(twobingoApi.getGridsForUser()).rejects.toThrow()

    mockResponse(200, '[]')
    await twobingoApi.getGridsForUser()

    expect(fetch.mock.calls[0][1].headers.Authorization).toBe('Bearer guest-1')
  })
})

describe('twobingoApi error messages (error codes)', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('shows the translated text of the error code', async () => {
    localStorage.setItem('locale', 'fr-FR')
    mockResponse(409, JSON.stringify({ code: 'E005-pseudo-used', message: 'This pseudo is already used in this grid' }))

    await expect(twobingoApi.joinGrid('share-1', 'Toto')).rejects.toMatchObject({
      code: 'E005-pseudo-used',
      status: 409,
      message: 'Ce pseudo est déjà utilisé dans cette grille. Veuillez en choisir un autre.',
    })
  })

  it('translates the login error', async () => {
    mockResponse(401, JSON.stringify({ code: 'E003-invalid-credentials', message: 'Invalid username or password' }))

    await expect(twobingoApi.login('bob', 'bad')).rejects.toThrow('Wrong username or password.')
  })
})

describe('twobingoApi.joinGrid and the guest token (TBBUG-028)', () => {
  beforeEach(() => {
    localStorage.clear()
    mockResponse(200, JSON.stringify({ gridId: 7, pseudo: 'Toto', status: 'APPROVED' }))
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('sends the older guest token in the body with the account token', async () => {
    guestSession.save('guest-1', 'Toto')
    localStorage.setItem('connectionToken', 'account-1')

    await twobingoApi.joinGrid('share-1', 'Toto')

    const [, options] = fetch.mock.calls[0]
    expect(options.headers.Authorization).toBe('Bearer account-1')
    expect(JSON.parse(options.body)).toEqual({ pseudo: 'Toto', guestToken: 'guest-1' })
  })

  it.each([
    ['only a guest token', 'guest-1', null, 'Bearer guest-1'],
    ['only an account token', null, 'account-1', 'Bearer account-1'],
    ['no token', null, null, undefined],
  ])('sends only the pseudo in the body with %s', async (_name, guestToken, accountToken, authorization) => {
    if (guestToken) guestSession.save(guestToken, 'Toto')
    if (accountToken) localStorage.setItem('connectionToken', accountToken)

    await twobingoApi.joinGrid('share-1', 'Toto')

    const [, options] = fetch.mock.calls[0]
    expect(options.headers.Authorization).toBe(authorization)
    expect(JSON.parse(options.body)).toEqual({ pseudo: 'Toto' })
  })
})

describe('twobingoApi.kickParticipation (TB-22)', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('sends PUT .../kick with the account token', async () => {
    localStorage.setItem('connectionToken', 'account-1')
    mockResponse(200, JSON.stringify({ id: 7, status: 'KICKED' }))

    await expect(twobingoApi.kickParticipation(3, 7)).resolves.toEqual({ id: 7, status: 'KICKED' })

    const [url, options] = global.fetch.mock.calls[0]
    expect(url).toMatch(/\/grids\/3\/participations\/7\/kick$/)
    expect(options.method).toBe('PUT')
    expect(options.headers.Authorization).toBe('Bearer account-1')
  })

  it('translates the error when the creator tries to remove themselves', async () => {
    localStorage.setItem('connectionToken', 'account-1')
    mockResponse(409, JSON.stringify({ code: 'E029-creator-not-kickable', message: 'x' }))

    await expect(twobingoApi.kickParticipation(3, 1)).rejects.toMatchObject({
      code: 'E029-creator-not-kickable',
      status: 409,
      message: 'The creator of the grid cannot be removed from it.',
    })
  })
})

describe('twobingoApi.banParticipation (TB-22)', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('sends PUT .../ban with the account token', async () => {
    localStorage.setItem('connectionToken', 'account-1')
    mockResponse(200, JSON.stringify({ id: 7, status: 'BANNED' }))

    await expect(twobingoApi.banParticipation(3, 7)).resolves.toEqual({ id: 7, status: 'BANNED' })

    const [url, options] = global.fetch.mock.calls[0]
    expect(url).toMatch(/\/grids\/3\/participations\/7\/ban$/)
    expect(options.method).toBe('PUT')
    expect(options.headers.Authorization).toBe('Bearer account-1')
  })

  it('translates the error when the player is already banned', async () => {
    localStorage.setItem('connectionToken', 'account-1')
    mockResponse(409, JSON.stringify({ code: 'E032-participation-already-banned', message: 'x' }))

    await expect(twobingoApi.banParticipation(3, 7)).rejects.toMatchObject({
      code: 'E032-participation-already-banned',
      status: 409,
      message: 'This player is already banned.',
    })
  })

  it('translates the error when a kick is refused in OPEN mode', async () => {
    localStorage.setItem('connectionToken', 'account-1')
    mockResponse(409, JSON.stringify({ code: 'E031-kick-needs-approval-mode', message: 'x' }))

    await expect(twobingoApi.kickParticipation(3, 7)).rejects.toMatchObject({
      code: 'E031-kick-needs-approval-mode',
      status: 409,
    })
  })
})

describe('twobingoApi and the cleanup of the admin (TB-16)', () => {
  beforeEach(() => {
    localStorage.clear()
    localStorage.setItem('connectionToken', 'admin-1')
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it.each([
    ['getCleanupStatus', 'GET'],
    ['runCleanup', 'POST'],
  ])('%s sends the account token without a body', async (method, httpMethod) => {
    mockResponse(200, JSON.stringify({ failures: 0 }))

    expect(await twobingoApi[method]()).toEqual({ failures: 0 })

    const [url, options] = fetch.mock.calls[0]
    expect(url).toMatch(/\/admin\/cleanup$/)
    expect(options).toMatchObject({ method: httpMethod, headers: { Authorization: 'Bearer admin-1' } })
    expect(options.body).toBeUndefined()
  })

  it.each(['getCleanupStatus', 'runCleanup'])('%s translates the refusal for a normal user', async (method) => {
    mockResponse(403, JSON.stringify({ code: 'E041-admin-only', message: 'backend text' }))

    await expect(twobingoApi[method]()).rejects.toMatchObject({
      code: 'E041-admin-only', status: 403, message: 'Only the administrator can do this.',
    })
    expect(localStorage.getItem('connectionToken')).toBe('admin-1')
  })
})
