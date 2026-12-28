import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useAdminStore } from '../admin'
import { useUserStore } from '../user'
import { twobingoApi } from '../../services/api'

vi.mock('../../services/api', () => ({
  twobingoApi: { getCleanupStatus: vi.fn(), runCleanup: vi.fn() },
}))

const before = { automatic: true, grids: [{ id: 1 }], accounts: [] }
const run = { runAt: '2026-12-25T10:00:00', automatic: false, deletedGrids: 1, deletedAccounts: 0, failures: 0 }
const after = { automatic: true, grids: [], accounts: [], lastRun: run }

// a request that the test answers later
const pending = () => {
  let resolve
  const promise = new Promise((done) => { resolve = done })
  return { promise, resolve }
}

describe('admin store (TB-16)', () => {
  let store
  let userStore

  beforeEach(() => {
    vi.resetAllMocks()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    setActivePinia(createPinia())
    userStore = useUserStore()
    userStore.currentUser = { username: 'root', admin: true }
    store = useAdminStore()
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('fetches the cleanup status', async () => {
    const request = pending()
    twobingoApi.getCleanupStatus.mockReturnValue(request.promise)

    const fetching = store.fetchCleanup()
    expect(store.loading).toBe(true)
    request.resolve(before)
    await fetching

    expect(store.status).toEqual(before)
    expect(store.loading).toBe(false)
    expect(store.error).toBeNull()
  })

  it('keeps the error of a failed fetch, until the next one works', async () => {
    twobingoApi.getCleanupStatus.mockRejectedValueOnce(new Error('Refused')).mockResolvedValueOnce(before)

    await store.fetchCleanup()
    expect(store.error).toBe('Refused')
    expect(store.loading).toBe(false)

    await store.fetchCleanup()
    expect(store.error).toBeNull()
  })

  it('runs the cleanup, then fetches the candidates again', async () => {
    twobingoApi.runCleanup.mockResolvedValue(run)
    twobingoApi.getCleanupStatus.mockResolvedValue(after)
    store.status = before

    await store.runCleanup()

    expect(store.lastResult).toEqual(run)
    expect(store.status).toEqual(after)
    expect(store.loading).toBe(false)
  })

  it('keeps the candidates and does not fetch when the run fails', async () => {
    twobingoApi.runCleanup.mockRejectedValue(new Error('Run failed'))
    store.status = before

    await store.runCleanup()

    expect(store.error).toBe('Run failed')
    expect(store.lastResult).toBeNull()
    expect(store.status).toEqual(before)
    expect(twobingoApi.getCleanupStatus).not.toHaveBeenCalled()
  })

  it('shows the result and the error, without the old candidates, when only the refresh fails', async () => {
    twobingoApi.runCleanup.mockResolvedValue(run)
    twobingoApi.getCleanupStatus.mockRejectedValue(new Error('Refresh failed'))
    store.status = before

    await store.runCleanup()

    expect(store.lastResult).toEqual(run)
    expect(store.error).toBe('Refresh failed')
    expect(store.status).toBeNull()
    expect(store.loading).toBe(false)
  })

  it('does one action at a time', async () => {
    const request = pending()
    twobingoApi.runCleanup.mockReturnValue(request.promise)
    twobingoApi.getCleanupStatus.mockResolvedValue(after)

    const running = store.runCleanup()
    await store.runCleanup()
    await store.fetchCleanup()
    expect(twobingoApi.runCleanup).toHaveBeenCalledTimes(1)
    expect(twobingoApi.getCleanupStatus).not.toHaveBeenCalled()

    request.resolve(run)
    await running
    expect(store.status).toEqual(after)
  })

  it('clears the data when the user is not the admin any more', () => {
    store.status = before
    store.lastResult = run
    store.error = 'Failed'

    userStore.currentUser = {}

    expect(store.isAdmin).toBe(false)
    expect(store.status).toBeNull()
    expect(store.lastResult).toBeNull()
    expect(store.error).toBeNull()
  })

  it('ignores an answer received after the logout', async () => {
    const request = pending()
    twobingoApi.runCleanup.mockReturnValue(request.promise)

    const running = store.runCleanup()
    userStore.currentUser = {}
    request.resolve(run)
    await running

    expect(store.lastResult).toBeNull()
    expect(store.loading).toBe(false)
    expect(twobingoApi.getCleanupStatus).not.toHaveBeenCalled()
  })
})
