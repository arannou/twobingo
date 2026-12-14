import { describe, it, expect, beforeEach, vi } from 'vitest'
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
})
