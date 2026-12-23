import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { io } from 'socket.io-client'
import { HIDDEN_DELAY, NotificationCenter } from '../notificationCenter'

vi.mock('socket.io-client', () => ({ io: vi.fn() }))

const makeSocket = () => ({ on: vi.fn(), off: vi.fn(), emit: vi.fn(), disconnect: vi.fn(), connect: vi.fn() })

describe('NotificationCenter', () => {
  let socket
  let center

  beforeEach(() => {
    vi.resetAllMocks()
    vi.spyOn(console, 'log').mockImplementation(() => {})
    socket = makeSocket()
    io.mockReturnValue(socket)
    localStorage.clear()
    localStorage.setItem('twobingo:guestToken', 'guest-1')
    center = new NotificationCenter('http://test')
    // on the play page
    center.active = true
  })

  afterEach(() => center.stop())

  it('authenticates with the account token, else the guest token', () => {
    center.connect()
    const { auth } = io.mock.calls[0][1]
    const callback = vi.fn()

    localStorage.setItem('twobingo:guestToken', 'guest-1')
    auth(callback)
    expect(callback).toHaveBeenLastCalledWith({ token: 'guest-1' })

    localStorage.setItem('connectionToken', 'user-1')
    auth(callback)
    expect(callback).toHaveBeenLastCalledWith({ token: 'user-1' })
  })

  it('uses the address of the site by default', () => {
    new NotificationCenter().connect()

    expect(io.mock.calls[0][0]).toBe('/')
  })

  it('opens no socket without a token, then opens it after a login', async () => {
    localStorage.clear()
    await center.connect()
    await center.reconnect()
    expect(io).not.toHaveBeenCalled()

    localStorage.setItem('connectionToken', 'user-1')
    center.reconnect()

    expect(io).toHaveBeenCalledTimes(1)
  })

  it('closes the socket after a logout, without opening it again', () => {
    center.connect()
    localStorage.clear()

    center.reconnect()

    expect(socket.disconnect).toHaveBeenCalled()
    expect(socket.connect).not.toHaveBeenCalled()
  })

  describe('only on the play page (TB-26)', () => {
    let hidden

    const setHidden = (value) => {
      hidden = value
      document.dispatchEvent(new Event('visibilitychange'))
    }

    beforeEach(() => {
      vi.useFakeTimers()
      hidden = false
      vi.spyOn(document, 'hidden', 'get').mockImplementation(() => hidden)
      center.active = false
    })

    afterEach(() => vi.useRealTimers())

    it('stays closed before start() and after stop()', () => {
      center.reconnect()
      expect(io).not.toHaveBeenCalled()

      center.start()
      expect(io).toHaveBeenCalledTimes(1)

      center.stop()
      center.reconnect()
      expect(socket.disconnect).toHaveBeenCalled()
      expect(socket.connect).not.toHaveBeenCalled()
    })

    it('opens the same socket again for the next game', () => {
      center.start()
      center.stop()

      center.start()

      expect(io).toHaveBeenCalledTimes(1)
      expect(socket.connect).toHaveBeenCalledTimes(1)
    })

    it('closes the socket of a tab hidden for a long time, and opens it when the tab is visible', () => {
      center.start()
      setHidden(true)
      vi.advanceTimersByTime(HIDDEN_DELAY - 1)
      expect(socket.disconnect).not.toHaveBeenCalled()
      vi.advanceTimersByTime(1)
      expect(socket.disconnect).toHaveBeenCalledTimes(1)
      // e.g. a login in another component: the tab is still hidden
      center.reconnect()
      expect(socket.connect).not.toHaveBeenCalled()

      setHidden(false)

      expect(socket.connect).toHaveBeenCalledTimes(1)
    })

    it('keeps the socket of a tab hidden for a short time', () => {
      center.start()
      setHidden(true)
      vi.advanceTimersByTime(HIDDEN_DELAY / 2)
      setHidden(false)
      vi.advanceTimersByTime(HIDDEN_DELAY)

      expect(socket.disconnect).not.toHaveBeenCalled()
    })

    it('does nothing for a hidden tab after stop()', () => {
      center.start()
      center.stop()
      socket.disconnect.mockClear()

      setHidden(true)
      vi.advanceTimersByTime(HIDDEN_DELAY)
      setHidden(false)

      expect(socket.disconnect).not.toHaveBeenCalled()
      expect(socket.connect).not.toHaveBeenCalled()
    })
  })

  it('reconnects an existing socket, or connects a new one', () => {
    center.reconnect()
    expect(io).toHaveBeenCalledTimes(1)

    center.reconnect()

    expect(socket.disconnect).toHaveBeenCalled()
    expect(socket.connect).toHaveBeenCalled()
    expect(io).toHaveBeenCalledTimes(1)
  })

  it('attaches listeners registered before connect()', () => {
    const callback = () => {}
    center.on('cell:changed', callback)

    center.connect()

    expect(socket.on).toHaveBeenCalledWith('cell:changed', callback)
  })

  it('does not attach a listener removed before connect()', () => {
    const callback = () => {}
    center.on('cell:changed', callback)
    center.off('cell:changed', callback)

    center.connect()

    expect(socket.on).not.toHaveBeenCalledWith('cell:changed', callback)
  })

  it('attaches and removes listeners on a connected socket', () => {
    const callback = () => {}
    center.connect()

    center.on('grid:updated', callback)
    center.off('grid:updated', callback)

    expect(socket.on).toHaveBeenCalledWith('grid:updated', callback)
    expect(socket.off).toHaveBeenCalledWith('grid:updated', callback)
  })

  it('emits events once the socket exists', () => {
    center.emit('grid:join', { gridId: 1 })
    expect(socket.emit).not.toHaveBeenCalled()

    center.connect()
    center.emit('grid:join', { gridId: 1 })

    expect(socket.emit).toHaveBeenCalledWith('grid:join', { gridId: 1 })
  })
})
