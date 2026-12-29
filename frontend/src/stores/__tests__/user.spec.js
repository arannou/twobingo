import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useUserStore } from '../user'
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

  describe('password with special characters (TBBUG-021)', () => {
    it.each([
      ['p€ss', 'cOKCrHNz'],
      ['cœur', 'Y8WTdXI='],
      ['🎲', '8J+Osg=='],
      ['\ud83c', '77+9'], // lone surrogate: replaced by TextEncoder
      ['é€', 'w6nigqw='],
      // Latin-1 only: the value of the existing accounts
      ['pâssé£ÿ', btoa('pâssé£ÿ')],
    ])('registers and logs in with %j', async (password, encoded) => {
      twobingoApi.register.mockResolvedValue(user)
      twobingoApi.login.mockResolvedValue(user)

      await store.register('ann', password, password)
      expect(twobingoApi.register).toHaveBeenCalledWith('ann', encoded)
      expect(store.loading).toBe(false)

      await store.login('ann', password)
      expect(twobingoApi.login).toHaveBeenCalledWith('ann', encoded)
      expect(store.loading).toBe(false)
      expect(store.error).toBeNull()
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
})
