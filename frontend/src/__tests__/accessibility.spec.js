import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { mount, enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createI18n } from 'vue-i18n'
import axe from 'axe-core'
import App from '../App.vue'
import { useGridStore } from '../stores/grid'
import { useUserStore } from '../stores/user'
import router from '../router'
import enUS from '../locales/en-US.json'
import frFR from '../locales/fr-FR.json'

// Accessibility audit of the main pages with axe (TB-11), with the real router and texts.
// jsdom does not draw the page: the colour contrast is not checked here.

enableAutoUnmount(afterEach)

const cells = (checked = 0) => Array.from({ length: 9 }, (_, index) => ({
  id: index + 1, position: index + 1, content: 'Cell text ' + (index + 1), isChecked: index < checked,
}))

const grid = (overrides = {}) => ({
  id: 1, name: 'My grid', description: 'A grid', size: 3, theme: 'default', color: 'Blue', isArchived: false,
  joinMode: 'APPROVAL', cellOrder: 'FIXED', displayOrder: null, shareURL: 'share-1', creatorUsername: 'ann',
  participationStatus: 'APPROVED', cells: cells(), ...overrides,
})

const participations = {
  approved: [
    { id: 1, pseudo: 'Ann', color: '#e57373', status: 'APPROVED', creator: true },
    { id: 2, pseudo: 'Bob', color: '#64b5f6', status: 'APPROVED', creator: false },
  ],
  pending: [{ id: 3, pseudo: 'Carl', color: '#81c784', status: 'PENDING', creator: false }],
}

const cleanupRun = { runAt: '2026-12-24T03:00:00', automatic: true, deletedGrids: 1, deletedAccounts: 0, failures: 1 }

const cleanup = {
  automatic: true, archivedGridMonths: 12, inactiveAccountYears: 2,
  grids: [{ id: 1, name: 'Old grid', lastActivityAt: '2025-01-02T03:04:05' }],
  accounts: [{ id: 2, username: 'bob', lastActivityAt: '2024-01-02T03:04:05', gridCount: 3 }],
  lastRun: cleanupRun,
}

const openPage = async (path, { username = 'ann', admin = false, gridState = {}, adminState = {}, toasts = [], locale = 'en-US' } = {}) => {
  await router.push(path)
  const i18n = createI18n({ legacy: false, locale, messages: { 'en-US': enUS, 'fr-FR': frFR } })
  const pinia = createTestingPinia({
    createSpy: vi.fn,
    initialState: {
      user: { currentUser: username ? { username, admin, avatarImagePath: 'mint.svg' } : {} },
      grid: { participations, ...gridState },
      admin: adminState,
      toast: { toasts },
    },
  })
  // the actions are mocks: the pages show the state above
  useUserStore(pinia).getLoggedUser.mockResolvedValue(null)
  useGridStore(pinia).fetchGridById.mockResolvedValue(gridState.selectedGrid)
  const wrapper = mount(App, { attachTo: document.body, global: { plugins: [pinia, router, i18n] } })
  await flushPromises()
  return wrapper
}

// a readable list of the problems: rule, impact and element
const audit = async (wrapper) => {
  const { violations, passes } = await axe.run(wrapper.element, {
    rules: { 'color-contrast': { enabled: false } },
  })
  expect(passes.length).toBeGreaterThan(0)
  return violations.flatMap(({ id, impact, nodes }) => nodes.map((node) => `${id} (${impact}): ${node.html}`))
}

describe('Accessibility audit (TB-11)', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.spyOn(console, 'log').mockImplementation(() => {})
    // jsdom cannot scroll
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
    // axe draws text to find icon fonts, jsdom cannot
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null)
  })

  it.each([
    ['login', '/login', { username: null }, '#login-username'],
    ['register', '/register', { username: null }, '#register-username'],
    ['dashboard of a visitor', '/', { username: null }, '.no-items'],
    ['dashboard', '/', { gridState: { grids: [grid(), grid({ id: 2, name: 'Pending', creatorUsername: 'bob', participationStatus: 'PENDING', cells: [] })] } }, '.grid-list'],
    ['dashboard with messages', '/', { gridState: { error: 'Failed', infoMessage: 'Deleted' } }, '.error-message'],
    ['grid creation', '/grid-creator', {}, '#grid-cell-order'],
    ['grid edition, game started', '/grid-editor?gridId=1', { gridState: { selectedGrid: grid({ cellOrder: 'RANDOM', cells: cells(2) }) } }, '#cell-order-locked'],
    ['play', '/play/1', { gridState: { selectedGrid: grid({ cells: cells(2) }) } }, '.check-input'],
    ['play, grid completed', '/play/1', { gridState: { selectedGrid: grid({ cells: cells(9) }) } }, '.completed-message'],
    ['play, archived grid', '/play/1', { gridState: { selectedGrid: grid({ isArchived: true }) } }, '.info-message'],
    ['join as a guest', '/join/share-1', { username: null }, '#join-pseudo'],
    ['toast', '/', { toasts: [{ id: 1, type: 'error', message: 'Failed' }] }, '.toast-error'],
    ['about', '/about', { username: null }, '.static-page li'],
    ['legal notice', '/legal', { username: null }, '.static-page h4'],
    ['contact', '/contact', { username: null }, '.static-page p'],
    ['cleanup', '/admin/cleanup', { admin: true, adminState: { status: cleanup, lastResult: cleanupRun, error: 'Failed' } }, 'table'],
    ['cleanup, nothing to delete', '/admin/cleanup', { admin: true, adminState: { status: { ...cleanup, grids: [], accounts: [] } } }, '.no-candidates'],
    ['cleanup, not the admin', '/admin/cleanup', {}, '.admin-only'],
    ['play in French', '/play/1', { locale: 'fr-FR', gridState: { selectedGrid: grid() } }, '.check-input'],
  ])('finds no problem: %s', async (_, path, options, expected) => {
    const wrapper = await openPage(path, options)
    // the page is really displayed: an empty page has no problem
    expect(wrapper.find(expected).exists()).toBe(true)

    expect(await audit(wrapper)).toEqual([])
  })

  it('finds no problem: cleanup confirmation', async () => {
    const wrapper = await openPage('/admin/cleanup', { admin: true, adminState: { status: cleanup } })
    await wrapper.find('.run-button').trigger('click')
    expect(wrapper.find('.cleanup-confirmation').exists()).toBe(true)

    expect(await audit(wrapper)).toEqual([])
  })

  it('finds a missing label', async () => {
    const wrapper = await openPage('/login', { username: null })
    wrapper.find('label[for="login-username"]').element.remove()

    expect(await audit(wrapper)).toEqual([expect.stringMatching(/^label \(critical\)/)])
  })
})
