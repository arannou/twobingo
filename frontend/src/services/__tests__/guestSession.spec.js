import { describe, it, expect, beforeEach } from 'vitest'
import { forgetToken, guestSession, getAuthToken } from '../guestSession'

describe('guestSession', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('keeps the guest token and the last pseudo', () => {
    guestSession.save('guest-1', 'Toto')

    expect(guestSession.getToken()).toBe('guest-1')
    expect(guestSession.getPseudo()).toBe('Toto')
  })

  it('keeps the current values when a value is missing', () => {
    guestSession.save('guest-1', 'Toto')
    guestSession.save(undefined, 'Titi')

    expect(guestSession.getToken()).toBe('guest-1')
    expect(guestSession.getPseudo()).toBe('Titi')
  })

  it('clears the guest session', () => {
    guestSession.save('guest-1', 'Toto')
    guestSession.clear()

    expect(guestSession.getToken()).toBeNull()
    expect(guestSession.getPseudo()).toBeNull()
  })

  describe('forgetToken', () => {
    it('forgets the account token and keeps the guest token', () => {
      guestSession.save('guest-1', 'Toto')
      localStorage.setItem('connectionToken', 'user-1')

      forgetToken('user-1')

      expect(localStorage.getItem('connectionToken')).toBeNull()
      expect(getAuthToken()).toBe('guest-1')
    })

    it('keeps the stored tokens when another token is refused', () => {
      guestSession.save('guest-1', 'Toto')
      localStorage.setItem('connectionToken', 'user-2')

      forgetToken('user-1')
      forgetToken(null)

      expect(localStorage.getItem('connectionToken')).toBe('user-2')
      expect(guestSession.getToken()).toBe('guest-1')
    })
  })

  describe('getAuthToken', () => {
    it('returns null without any token', () => {
      expect(getAuthToken()).toBeNull()
    })

    it('prefers the account token to the guest token', () => {
      guestSession.save('guest-1', 'Toto')
      expect(getAuthToken()).toBe('guest-1')

      localStorage.setItem('connectionToken', 'user-1')
      expect(getAuthToken()).toBe('user-1')
    })

    it('ignores an "undefined" account token', () => {
      localStorage.setItem('connectionToken', 'undefined')
      guestSession.save('guest-1', 'Toto')

      expect(getAuthToken()).toBe('guest-1')
    })
  })
})
