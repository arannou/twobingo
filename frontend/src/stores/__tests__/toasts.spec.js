import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useToastStore, TOAST_DURATION } from '../toasts'

describe('toasts store (TB-12)', () => {
  let store

  beforeEach(() => {
    vi.useFakeTimers()
    setActivePinia(createPinia())
    store = useToastStore()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('adds a success and an error toast', () => {
    store.success('Saved')
    store.error('Failed')

    expect(store.toasts.map((toast) => [toast.type, toast.message])).toEqual([
      ['success', 'Saved'],
      ['error', 'Failed'],
    ])
  })

  it('shows the same error only once, for the full duration (TBBUG-022)', () => {
    store.error('Failed')
    vi.advanceTimersByTime(TOAST_DURATION - 1)
    store.error('Failed')

    expect(store.toasts).toHaveLength(1)
    vi.advanceTimersByTime(TOAST_DURATION - 1)
    expect(store.toasts).toHaveLength(1)
  })

  it('removes a toast after the default duration', () => {
    store.success('Saved')

    vi.advanceTimersByTime(TOAST_DURATION - 1)
    expect(store.toasts).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(store.toasts).toHaveLength(0)
  })

  it('keeps a toast with duration 0 until it is dismissed', () => {
    const id = store.error('Failed', 0)

    vi.advanceTimersByTime(TOAST_DURATION * 10)
    expect(store.toasts).toHaveLength(1)
    store.dismiss(id)
    expect(store.toasts).toHaveLength(0)
  })

  it('dismisses only the given toast', () => {
    const first = store.success('one')
    store.success('two')

    store.dismiss(first)

    expect(store.toasts.map((toast) => toast.message)).toEqual(['two'])
  })

  it('ignores an empty message', () => {
    expect(store.error('')).toBeNull()
    expect(store.toasts).toHaveLength(0)
  })

  it('clears all toasts', () => {
    store.success('one')
    store.error('two')

    store.clear()
    vi.advanceTimersByTime(TOAST_DURATION)

    expect(store.toasts).toHaveLength(0)
  })
})
