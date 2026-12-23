import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'

const ok = () => Promise.resolve({ ok: true, status: 200 })
const down = () => Promise.reject(new TypeError('Failed to fetch'))
const paths = () => fetch.mock.calls.map(([url]) => url)

describe('backend (TB-26)', () => {
  let backend

  beforeEach(async () => {
    vi.useFakeTimers()
    localStorage.clear()
    global.fetch = vi.fn(ok)
    // the module keeps the time of the last answer
    vi.resetModules()
    backend = await import('../backend')
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllEnvs()
  })

  it('starts at once when the backend runs, without the loading screen', async () => {
    const start = backend.startApp()
    expect(backend.isStarting.value).toBe(true)
    await start

    expect(backend.isStarting.value).toBe(false)
    expect(backend.isSlow.value).toBe(false)
    expect(paths()).toEqual(['/api/twobingo/health'])
  })

  it('shows the loading screen and checks again until the backend answers', async () => {
    fetch.mockImplementationOnce(down).mockImplementationOnce(() => Promise.resolve({ ok: false, status: 503 }))
    const start = backend.startApp()
    await vi.advanceTimersByTimeAsync(backend.SLOW_AFTER)
    expect(backend.isSlow.value).toBe(true)

    await vi.advanceTimersByTimeAsync(2 * backend.RETRY_DELAY)
    await start

    expect(fetch).toHaveBeenCalledTimes(3)
    expect(backend.isSlow.value).toBe(false)
    expect(backend.isStarting.value).toBe(false)
  })

  it('gives up after a while, then can try again', async () => {
    fetch.mockImplementation(down)
    const start = backend.startApp()
    await vi.advanceTimersByTimeAsync(backend.GIVE_UP_AFTER + backend.RETRY_DELAY)
    await start
    expect(backend.isUnavailable.value).toBe(true)
    // the pages still wait
    expect(backend.isStarting.value).toBe(true)

    fetch.mockImplementation(ok)
    await backend.startApp()

    expect(backend.isUnavailable.value).toBe(false)
    expect(backend.isStarting.value).toBe(false)
  })

  it('checks the backend before a request after a pause, and sends the request once', async () => {
    await backend.startApp()
    await backend.backendFetch('/grids', { method: 'POST' })
    expect(paths()).toEqual(['/api/twobingo/health', '/api/twobingo/grids'])
    fetch.mockClear()

    vi.advanceTimersByTime(backend.IDLE_AFTER + 1)
    fetch.mockImplementationOnce(down)
    const request = backend.backendFetch('/grids', { method: 'POST' })
    await vi.advanceTimersByTimeAsync(backend.RETRY_DELAY)
    await request

    expect(paths()).toEqual(['/api/twobingo/health', '/api/twobingo/health', '/api/twobingo/grids'])
  })

  it('does not send the request when the backend does not start', async () => {
    await backend.startApp()
    vi.advanceTimersByTime(backend.IDLE_AFTER + 1)
    fetch.mockClear()
    fetch.mockImplementation(down)

    const result = expect(backend.backendFetch('/grids', { method: 'POST' }))
      .rejects.toMatchObject({ code: 'server-unavailable', message: 'The server does not answer. Please try again.' })
    await vi.advanceTimersByTimeAsync(backend.GIVE_UP_AFTER + backend.RETRY_DELAY)
    await result

    expect(paths()).not.toContain('/api/twobingo/grids')
  })

  it('can use a backend on another address', async () => {
    vi.stubEnv('VITE_BACKEND_URL', 'https://api.example.com/')
    vi.resetModules()
    backend = await import('../backend')

    await backend.backendFetch('/health')

    expect(backend.BACKEND_URL).toBe('https://api.example.com')
    expect(paths()).toEqual(['https://api.example.com/api/twobingo/health'])
  })
})
