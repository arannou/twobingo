import { describe, it, expect, beforeEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useNotificationStore } from '../notifications'

const center = vi.hoisted(() => ({
  start: vi.fn(),
  stop: vi.fn(),
  on: vi.fn(),
  off: vi.fn(),
  emit: vi.fn(),
  isSocketConnected: vi.fn(),
}))

vi.mock('../../services/notificationCenter.js', () => ({
  useNotificationCenter: () => center,
}))

// calls the listeners registered on the fake notification center for an event
const fire = (event, ...args) => {
  center.on.mock.calls.filter(([name]) => name === event).forEach(([, callback]) => callback(...args))
}

describe('notifications store', () => {
  let store

  beforeEach(() => {
    vi.resetAllMocks()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    setActivePinia(createPinia())
    store = useNotificationStore()
  })

  describe('connection', () => {
    it('opens the connection and follows its status', async () => {
      await store.start()
      expect(center.start).toHaveBeenCalled()

      fire('connect')
      expect(store.connectionStatus).toBe(true)
      fire('disconnect')
      expect(store.connectionStatus).toBe(false)
    })

    it('does not throw when the connection fails', async () => {
      center.start.mockRejectedValue(new Error('refused'))

      await expect(store.start()).resolves.toBeUndefined()
      expect(store.connectionStatus).toBe(false)
    })

    it('closes the connection', () => {
      fire('connect')

      store.stop()

      expect(center.stop).toHaveBeenCalled()
      expect(store.connectionStatus).toBe(false)
    })
  })

  describe('events', () => {
    it('adds and removes event listeners', () => {
      const callback = () => {}

      store.onEvent('cell:changed', callback)
      store.offEvent('cell:changed', callback)

      expect(center.on).toHaveBeenCalledWith('cell:changed', callback)
      expect(center.off).toHaveBeenCalledWith('cell:changed', callback)
    })

    it('emits events to the server', () => {
      store.emitEvent('ping', { a: 1 })

      expect(center.emit).toHaveBeenCalledWith('ping', { a: 1 })
    })
  })

  describe('grid rooms', () => {
    it('joins and leaves a grid room when connected', () => {
      center.isSocketConnected.mockReturnValue(true)

      expect(store.joinGridRoom(4)).toBe(true)
      expect(store.leaveGridRoom(4)).toBe(true)

      expect(center.emit).toHaveBeenNthCalledWith(1, 'grid:join', { gridId: 4 })
      expect(center.emit).toHaveBeenNthCalledWith(2, 'grid:leave', { gridId: 4 })
    })

    it('does not emit while disconnected', () => {
      center.isSocketConnected.mockReturnValue(false)

      expect(store.joinGridRoom(4)).toBe(false)
      expect(center.emit).not.toHaveBeenCalled()
    })

    it('does not emit without a grid id', () => {
      center.isSocketConnected.mockReturnValue(true)

      expect(store.joinGridRoom(null)).toBe(false)
      expect(store.leaveGridRoom(undefined)).toBe(false)
      expect(center.emit).not.toHaveBeenCalled()
    })
  })
})
