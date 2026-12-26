import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useUserStore } from '../user'
import { useToastStore } from '../toasts'
import { twobingoApi } from '../../services/api'

vi.mock('../../services/api', () => ({
  twobingoApi: {
    validateToken: vi.fn(),
    register: vi.fn(),
    login: vi.fn(),
    logout: vi.fn(),
  },
}))

// use the real API service on top of a fake fetch, to test the store with real server answers
async function useRealApi(method, fetchMock) {
  const actual = await vi.importActual('../../services/api')
  twobingoApi[method].mockImplementation((...args) => actual.twobingoApi[method](...args))
  vi.stubGlobal('fetch', fetchMock)
}

function answer(status, code) {
  return vi.fn().mockResolvedValue({
    ok: false,
    status,
    text: () => Promise.resolve(JSON.stringify({ code, message: 'backend text' })),
  })
}

const user = { id: 1, username: 'ann', connectionToken: 'token-1' }

describe('user store', () => {
  let store

  beforeEach(() => {
    vi.resetAllMocks()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.spyOn(console, 'log').mockImplementation(() => {})
    localStorage.clear()
    setActivePinia(createPinia())
    store = useUserStore()
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  describe('getLoggedUser', () => {
    it('returns null without a stored token', async () => {
      expect(await store.getLoggedUser()).toBeNull()
      expect(twobingoApi.validateToken).not.toHaveBeenCalled()
    })

    it('removes an "undefined" token', async () => {
      localStorage.setItem('connectionToken', 'undefined')

      expect(await store.getLoggedUser()).toBeNull()
      expect(localStorage.getItem('connectionToken')).toBeNull()
    })

    it('loads the user of a valid token', async () => {
      localStorage.setItem('connectionToken', 'token-1')
      twobingoApi.validateToken.mockResolvedValue(user)

      const result = await store.getLoggedUser()

      expect(twobingoApi.validateToken).toHaveBeenCalledWith('token-1')
      expect(result).toEqual(user)
      expect(store.currentUser).toEqual(user)
    })

    it('stores the error when the token is rejected', async () => {
      localStorage.setItem('connectionToken', 'expired')
      twobingoApi.validateToken.mockRejectedValue(new Error('Invalid token'))

      await store.getLoggedUser()

      expect(store.error).toBe('Invalid token')
      expect(store.loading).toBe(false)
    })
  })

  describe('getLoggedUser with an expired session (TB-24)', () => {
    beforeEach(() => {
      vi.spyOn(console, 'info').mockImplementation(() => {})
      localStorage.setItem('connectionToken', 'token-1')
      store.currentUser = user
    })

    it('forgets the token and the user on E001', async () => {
      await useRealApi('validateToken', answer(401, 'E001-invalid-token'))

      await store.getLoggedUser()

      expect(localStorage.getItem('connectionToken')).toBeNull()
      expect(store.currentUser).toEqual({})
      expect(store.error).toBe('Your session is not valid any more. Please log in again.')
    })

    it.each([
      ['a server error', answer(500, 'E000-internal-error')],
      ['a network error', vi.fn().mockRejectedValue(new TypeError('Failed to fetch'))],
    ])('keeps the token and the user on %s', async (_name, fetchMock) => {
      await useRealApi('validateToken', fetchMock)

      await store.getLoggedUser()

      expect(localStorage.getItem('connectionToken')).toBe('token-1')
      expect(store.currentUser).toEqual(user)
      expect(store.error).toBeTruthy()
    })

    it('keeps the user who logged in while the old token was checked', async () => {
      await useRealApi('validateToken', vi.fn().mockImplementation(async () => {
        localStorage.setItem('connectionToken', 'token-2')
        return answer(401, 'E001-invalid-token')()
      }))

      await store.getLoggedUser()

      expect(localStorage.getItem('connectionToken')).toBe('token-2')
      expect(store.currentUser).toEqual(user)
    })
  })

  describe('register', () => {
    it('requires all fields', async () => {
      await store.register('ann', '', '')

      expect(store.error).toBe('All fields are required')
      expect(twobingoApi.register).not.toHaveBeenCalled()
    })

    it('requires matching passwords', async () => {
      await store.register('ann', 'secret', 'other')

      expect(store.error).toBe('Passwords do not match')
      expect(twobingoApi.register).not.toHaveBeenCalled()
    })

    it('registers with an encoded password and keeps the token', async () => {
      twobingoApi.register.mockResolvedValue(user)

      await store.register('ann', 'secret', 'secret')

      expect(twobingoApi.register).toHaveBeenCalledWith('ann', btoa('secret'))
      expect(store.currentUser).toEqual(user)
      expect(localStorage.getItem('connectionToken')).toBe('token-1')
    })

    it('links the games of the guest of this browser when a pseudo is given', async () => {
      localStorage.setItem('twobingo:guestToken', 'guest-1')
      twobingoApi.register.mockResolvedValue({ ...user, linkedParticipations: 2 })

      await store.register('ann', 'secret', 'secret', ' Toto ')

      expect(twobingoApi.register).toHaveBeenCalledWith('ann', btoa('secret'), 'guest-1', 'Toto')
    })

    it('does not link anything without a guest token', async () => {
      twobingoApi.register.mockResolvedValue(user)

      await store.register('ann', 'secret', 'secret', 'Toto')

      expect(twobingoApi.register).toHaveBeenCalledWith('ann', btoa('secret'))
    })

    it('stores the error when the username is taken', async () => {
      twobingoApi.register.mockRejectedValue(new Error('Username already exists'))

      await store.register('ann', 'secret', 'secret')

      expect(store.error).toBe('Username already exists')
      expect(localStorage.getItem('connectionToken')).toBeNull()
    })
  })

  describe('login', () => {
    it('requires username and password', async () => {
      await store.login('ann', '')

      expect(store.error).toBe('Username and password are required')
      expect(twobingoApi.login).not.toHaveBeenCalled()
    })

    it('logs in and keeps the token', async () => {
      twobingoApi.login.mockResolvedValue(user)

      const result = await store.login('ann', 'secret')

      expect(twobingoApi.login).toHaveBeenCalledWith('ann', btoa('secret'))
      expect(result).toEqual(user)
      expect(localStorage.getItem('connectionToken')).toBe('token-1')
    })

    it('does not print the user or the token (TB-24)', async () => {
      twobingoApi.login.mockResolvedValue(user)

      await store.login('ann', 'secret')

      expect(console.log).not.toHaveBeenCalled()
    })

    it.each([
      ['en-US', 'Too many failed logins. Please try again in 15 minutes.'],
      ['fr-FR', 'Trop de connexions échouées. Veuillez réessayer dans 15 minutes.'],
    ])('shows the translated text when the login is blocked, in %s (TB-24)', async (locale, text) => {
      localStorage.setItem('locale', locale)
      await useRealApi('login', answer(429, 'E037-too-many-login-attempts'))

      expect(await store.login('ann', 'secret')).toBeUndefined()

      expect(store.error).toBe(text)
      expect(localStorage.getItem('connectionToken')).toBeNull()
    })

    it('stores the error for wrong credentials', async () => {
      twobingoApi.login.mockRejectedValue(new Error('Invalid credentials'))

      const result = await store.login('ann', 'wrong')

      expect(result).toBeUndefined()
      expect(store.error).toBe('Invalid credentials')
    })
  })

  describe('logout', () => {
    it('clears the user and the token', async () => {
      localStorage.setItem('connectionToken', 'token-1')
      store.currentUser = user
      twobingoApi.logout.mockResolvedValue(true)

      await store.logout()

      expect(twobingoApi.logout).toHaveBeenCalledWith('token-1')
      expect(store.currentUser).toEqual({})
      expect(localStorage.getItem('connectionToken')).toBeNull()
    })

    it('clears the local session even when the request fails', async () => {
      localStorage.setItem('connectionToken', 'token-1')
      store.currentUser = user
      twobingoApi.logout.mockRejectedValue(new Error('offline'))

      await store.logout()

      expect(store.error).toBe('offline')
      expect(store.currentUser).toEqual({})
      expect(localStorage.getItem('connectionToken')).toBeNull()
    })
  })

  // the real API service on top of a fake fetch
  describe('session that is over (TBBUG-022)', () => {
    const EXPIRED = 'Your session is not valid any more. Please log in again.'
    let api
    let toastStore

    const messages = () => toastStore.toasts.map((toast) => [toast.type, toast.message])
    const ok = (body) => vi.fn().mockResolvedValue({ ok: true, status: 200, json: () => Promise.resolve(body) })
    const sentToken = (call = 0) => fetch.mock.calls[call][1].headers.Authorization

    beforeEach(async () => {
      api = (await vi.importActual('../../services/api')).twobingoApi
      toastStore = useToastStore()
      localStorage.setItem('connectionToken', 'token-1')
      store.currentUser = user
    })

    afterEach(() => toastStore.clear())

    it.each([
      ['getGridById', () => api.getGridById(1)],
      ['updateCell', () => api.updateCell(1, { checked: true })],
      ['createGrid', () => api.createGrid({ name: 'x' })],
      ['updateGrid', () => api.updateGrid(1, { name: 'x' })],
    ])('clears the user and shows a toast when %s is refused', async (_name, send) => {
      vi.stubGlobal('fetch', answer(401, 'E001-invalid-token'))

      await expect(send()).rejects.toMatchObject({ code: 'E001-invalid-token' })

      expect(store.currentUser).toEqual({})
      expect(messages()).toEqual([['error', EXPIRED]])
    })

    it('tells the user when the stored token is refused at the first load', async () => {
      store.currentUser = {}
      vi.spyOn(console, 'info').mockImplementation(() => {})
      await useRealApi('validateToken', answer(401, 'E001-invalid-token'))

      await store.getLoggedUser()

      expect(messages()).toEqual([['error', EXPIRED]])
    })

    it('shows one toast when several requests are refused', async () => {
      vi.stubGlobal('fetch', answer(401, 'E001-invalid-token'))

      await Promise.allSettled([api.getGridById(1), api.getGridById(2), api.createGrid({})])

      expect(messages()).toEqual([['error', EXPIRED]])
    })

    it('says nothing when a guest token is refused', async () => {
      localStorage.clear()
      localStorage.setItem('twobingo:guestToken', 'guest-1')
      store.currentUser = {}
      vi.stubGlobal('fetch', answer(401, 'E001-invalid-token'))

      await expect(api.getGridById(1)).rejects.toThrow()

      expect(messages()).toEqual([])
    })

    it('keeps the user when a newer token was stored meanwhile', async () => {
      vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => {
        localStorage.setItem('connectionToken', 'token-2')
        return answer(401, 'E001-invalid-token')()
      }))

      await expect(api.getGridById(1)).rejects.toThrow()

      expect(store.currentUser).toEqual(user)
      expect(messages()).toEqual([])
    })

    it.each([
      ['getGridsForUser', () => api.getGridsForUser()],
      ['createGrid', () => api.createGrid({})],
      ['updateGrid', () => api.updateGrid(1, {})],
    ])('ends the session when the token is gone before %s, without using the guest token', async (_name, send) => {
      localStorage.removeItem('connectionToken')
      localStorage.setItem('twobingo:guestToken', 'guest-1')
      vi.stubGlobal('fetch', ok({}))

      await expect(send()).rejects.toMatchObject({ code: 'E001-invalid-token', message: EXPIRED })

      expect(fetch).not.toHaveBeenCalled()
      expect(store.currentUser).toEqual({})
      expect(messages()).toEqual([['error', EXPIRED]])
    })

    it('does not speak of a session to someone who never had one', async () => {
      localStorage.clear()
      store.currentUser = {}

      await expect(api.getGridsForUser()).rejects.toThrow('No authentication token found')
      await expect(api.createGrid({})).rejects.toThrow('No authentication token found')

      expect(messages()).toEqual([])
    })

    it('opens the joined game with the guest token when the account token was not known', async () => {
      vi.stubGlobal('fetch', ok({ gridId: 7, status: 'APPROVED', guestToken: 'guest-new' }))

      const participation = await api.joinGrid('share-1', 'Ann')
      localStorage.setItem('twobingo:guestToken', participation.guestToken)
      await api.getGridById(7)

      expect(sentToken(0)).toBe('Bearer token-1')
      expect(sentToken(1)).toBe('Bearer guest-new')
      expect(store.currentUser).toEqual({})
      expect(messages()).toEqual([['error', EXPIRED]])
    })

    it('joins as a guest, and says so, when the account token is gone', async () => {
      localStorage.removeItem('connectionToken')
      vi.stubGlobal('fetch', ok({ gridId: 7, status: 'APPROVED', guestToken: 'guest-new' }))

      await api.joinGrid('share-1', 'Ann')

      expect(sentToken()).toBeUndefined()
      expect(store.currentUser).toEqual({})
      expect(messages()).toEqual([['error', EXPIRED]])
    })

    it('keeps the session when the account joins a grid', async () => {
      vi.stubGlobal('fetch', ok({ gridId: 7, status: 'APPROVED' }))

      await api.joinGrid('share-1', 'Ann')

      expect(localStorage.getItem('connectionToken')).toBe('token-1')
      expect(store.currentUser).toEqual(user)
      expect(messages()).toEqual([])
    })

    it('shows no toast for a logout, also when the server refuses the token', async () => {
      await useRealApi('logout', answer(401, 'E001-invalid-token'))
      // another request is running and is refused before the end of the logout
      const running = api.getGridById(1).catch(() => {})

      await Promise.all([store.logout(), running])

      expect(fetch).toHaveBeenCalledTimes(2)
      expect(store.currentUser).toEqual({})
      expect(localStorage.getItem('connectionToken')).toBeNull()
      expect(messages()).toEqual([])
    })
  })
})
