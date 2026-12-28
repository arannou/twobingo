import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { mount, enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createI18n } from 'vue-i18n'
import CleanupPage from '../CleanupPage.vue'
import { useUserStore } from '../../../stores/user'
import { twobingoApi } from '../../../services/api'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

// the page with the real stores and texts, on top of a fake API

vi.mock('../../../services/api', () => ({
  twobingoApi: { getCleanupStatus: vi.fn(), runCleanup: vi.fn() },
}))

enableAutoUnmount(afterEach)

const run = (overrides = {}) => ({
  runAt: '2026-12-24T03:00:00', automatic: true, deletedGrids: 4, deletedAccounts: 2, failures: 0, ...overrides,
})

const status = (overrides = {}) => ({
  automatic: true,
  archivedGridMonths: 12,
  inactiveAccountYears: 2,
  grids: [
    { id: 1, name: 'Old grid', creatorUsername: 'ann', lastActivityAt: '2025-01-02T03:04:05' },
    { id: 2, name: 'Lost grid', lastActivityAt: '2025-02-03T03:04:05' },
  ],
  accounts: [{ id: 5, username: 'bob', lastActivityAt: '2024-01-02T03:04:05', gridCount: 3 }],
  ...overrides,
})

const admin = { username: 'root', admin: true }

const mountPage = async ({ user = admin, userLoading = false, locale = 'en-US' } = {}) => {
  const pinia = createPinia()
  const i18n = createI18n({ legacy: false, locale, messages: { 'en-US': enUS, 'fr-FR': frFR } })
  const userStore = useUserStore(pinia)
  userStore.currentUser = user
  userStore.loading = userLoading
  const wrapper = mount(CleanupPage, { attachTo: document.body, global: { plugins: [pinia, i18n] } })
  await flushPromises()
  return { wrapper, userStore, i18n }
}

const cellTexts = (wrapper, table) =>
  wrapper.findAll(`${table} tbody tr`).map((row) => row.findAll('th, td').map((cell) => cell.text()))

describe('CleanupPage (TB-16)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    twobingoApi.getCleanupStatus.mockResolvedValue(status({ lastRun: run() }))
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('shows the rules, the last run and the candidates', async () => {
    const { wrapper } = await mountPage()

    expect(wrapper.find('.cleanup-rules').text()).toContain('12 months')
    expect(wrapper.find('.cleanup-rules').text()).toContain('2 years')
    expect(wrapper.find('.cleanup-rules').text()).toContain('The automatic cleanup is on.')
    const lastRun = wrapper.find('.cleanup-last-run').text()
    expect(lastRun).toMatch(/Dec 24, 2026.*automatic/)
    expect(lastRun).toContain('Deleted grids: 4. Deleted accounts: 2.')
    expect(wrapper.find('.failures').exists()).toBe(false)
    expect(cellTexts(wrapper, '.grid-candidates')).toEqual([
      ['Old grid', 'ann', expect.stringContaining('Jan 2, 2025')],
      ['Lost grid', 'Unknown', expect.stringContaining('Feb 3, 2025')],
    ])
    expect(cellTexts(wrapper, '.account-candidates')).toEqual([['bob', '3', expect.stringContaining('Jan 2, 2024')]])
  })

  it('shows the dates in the current language', async () => {
    const { wrapper, i18n } = await mountPage()

    i18n.global.locale.value = 'fr-FR'
    await flushPromises()

    expect(wrapper.find('.account-candidates').text()).toContain('2 janv. 2024')
  })

  it('tells when the automatic cleanup is off, when it never ran, and when nothing must be deleted', async () => {
    twobingoApi.getCleanupStatus.mockResolvedValue(status({ automatic: false, grids: [], accounts: [] }))
    const { wrapper } = await mountPage()

    expect(wrapper.text()).toContain('The automatic cleanup is off.')
    expect(wrapper.text()).toContain('The cleanup never ran.')
    expect(wrapper.find('table').exists()).toBe(false)
    expect(wrapper.findAll('.no-candidates')).toHaveLength(2)
    expect(wrapper.find('.run-button').element.disabled).toBe(true)
  })

  it.each([[{}], [{ username: 'ann', admin: false }]])('does not call the API for %o', async (user) => {
    const { wrapper } = await mountPage({ user })

    expect(wrapper.text()).toContain('This page is reserved for the administrator.')
    expect(wrapper.find('button').exists()).toBe(false)
    expect(twobingoApi.getCleanupStatus).not.toHaveBeenCalled()
  })

  it('waits for the user on a page reload', async () => {
    const { wrapper, userStore } = await mountPage({ user: {}, userLoading: true })
    expect(wrapper.find('.admin-only').exists()).toBe(false)
    expect(twobingoApi.getCleanupStatus).not.toHaveBeenCalled()

    userStore.currentUser = admin
    userStore.loading = false
    await flushPromises()

    expect(twobingoApi.getCleanupStatus).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.grid-candidates').exists()).toBe(true)
  })

  it('hides the data after the logout', async () => {
    const { wrapper, userStore } = await mountPage()

    userStore.currentUser = {}
    await flushPromises()

    expect(wrapper.text()).not.toContain('Old grid')
    expect(wrapper.find('.admin-only').exists()).toBe(true)
  })

  it('shows an API error, and refreshes', async () => {
    twobingoApi.getCleanupStatus.mockRejectedValueOnce(new Error('Server error'))
    const { wrapper } = await mountPage()
    expect(wrapper.find('[role="alert"]').text()).toBe('Server error')
    expect(wrapper.find('.run-button').element.disabled).toBe(true)

    await wrapper.find('.refresh-button').trigger('click')
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.find('.run-button').element.disabled).toBe(false)
  })

  it('asks for a confirmation, then runs the cleanup and shows the result', async () => {
    let answerRun
    twobingoApi.runCleanup.mockReturnValue(new Promise((resolve) => { answerRun = resolve }))
    const { wrapper } = await mountPage()

    await wrapper.find('.run-button').trigger('click')
    await flushPromises()
    const confirmation = wrapper.find('.cleanup-confirmation')
    expect(confirmation.text()).toContain('The deletion is permanent.')
    expect(confirmation.text()).toContain('All the grids created by the deleted accounts are deleted too')
    expect(document.activeElement).toBe(wrapper.find('.cancel-button').element)
    expect(twobingoApi.runCleanup).not.toHaveBeenCalled()

    await wrapper.find('.confirm-button').trigger('click')
    expect(document.activeElement).toBe(wrapper.find('h2').element)
    expect(wrapper.find('.run-button').element.disabled).toBe(true)
    expect(wrapper.find('.refresh-button').element.disabled).toBe(true)

    twobingoApi.getCleanupStatus.mockResolvedValue(status({ grids: [], accounts: [] }))
    answerRun(run({ automatic: false, deletedGrids: 5, deletedAccounts: 1 }))
    await flushPromises()

    expect(twobingoApi.runCleanup).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.cleanup-result').text()).toContain('Deleted grids: 5. Deleted accounts: 1.')
    expect(wrapper.find('.cleanup-result .failures').exists()).toBe(false)
    expect(wrapper.findAll('.no-candidates')).toHaveLength(2)
  })

  it.each([
    ['the button', (wrapper) => wrapper.find('.cancel-button').trigger('click')],
    ['Escape', (wrapper) => wrapper.find('.cancel-button').trigger('keydown', { key: 'Escape' })],
  ])('cancels with %s', async (_, cancel) => {
    const { wrapper } = await mountPage()
    await wrapper.find('.run-button').trigger('click')

    await cancel(wrapper)
    await flushPromises()

    expect(wrapper.find('.cleanup-confirmation').exists()).toBe(false)
    expect(document.activeElement).toBe(wrapper.find('.run-button').element)
    expect(twobingoApi.runCleanup).not.toHaveBeenCalled()
  })

  it('shows the number of failures', async () => {
    twobingoApi.runCleanup.mockResolvedValue(run({ failures: 2 }))
    const { wrapper } = await mountPage()

    await wrapper.find('.run-button').trigger('click')
    await wrapper.find('.confirm-button').trigger('click')
    await flushPromises()

    expect(wrapper.find('.cleanup-result .failures').text()).toContain('Failed deletions: 2.')
  })

  it('shows the result and the error when only the refresh fails', async () => {
    twobingoApi.runCleanup.mockResolvedValue(run())
    const { wrapper } = await mountPage()
    twobingoApi.getCleanupStatus.mockRejectedValue(new Error('Refresh failed'))

    await wrapper.find('.run-button').trigger('click')
    await wrapper.find('.confirm-button').trigger('click')
    await flushPromises()

    expect(wrapper.find('.cleanup-result').exists()).toBe(true)
    expect(wrapper.find('[role="alert"]').text()).toBe('Refresh failed')
    expect(wrapper.find('.run-button').element.disabled).toBe(true)
  })
})
