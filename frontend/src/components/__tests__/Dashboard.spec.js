import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { mount, enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { createI18n } from 'vue-i18n'
import Dashboard from '../Dashboard.vue'
import GridCard from '../GridComponents/GridCard.vue'
import { useGridStore } from '../../stores/grid'
import { useUserStore } from '../../stores/user'
import { useToastStore } from '../../stores/toasts'
import { guestSession } from '../../services/guestSession'
import { twobingoApi } from '../../services/api'
import enUS from '../../locales/en-US.json'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../../services/api', () => ({ twobingoApi: { getGridsForUser: vi.fn(), deleteGrid: vi.fn() } }))

enableAutoUnmount(afterEach)

const active = [
  { id: 1, name: 'Mine', creatorUsername: 'ann' },
  { id: 2, name: 'Of Bob', creatorUsername: 'bob' },
]
const archived = [
  { id: 3, name: 'Mine, archived', creatorUsername: 'ann', isArchived: true },
  { id: 4, name: 'Of Bob, archived', creatorUsername: 'bob', isArchived: true },
]

const mountDashboard = async (username) => {
  const pinia = createPinia()
  const userStore = useUserStore(pinia)
  userStore.currentUser = username ? { username } : {}
  const i18n = createI18n({ legacy: false, locale: 'en-US', messages: { 'en-US': enUS } })
  const wrapper = mount(Dashboard, { global: { plugins: [pinia, i18n] } })
  await flushPromises()
  return { wrapper, userStore, gridStore: useGridStore(pinia) }
}

const names = (wrapper) => wrapper.findAllComponents(GridCard).map((card) => card.props('grid').name)
const checkbox = (wrapper, label) => wrapper.findAll('label').find((l) => l.text() === label).find('input')

describe('Dashboard filters (TBBUG-017)', () => {
  beforeEach(() => {
    localStorage.clear()
    twobingoApi.getGridsForUser.mockReset()
    twobingoApi.getGridsForUser.mockImplementation(async (isArchived) => ({ grids: isArchived ? archived : active }))
  })

  it('shows all the grids by default', async () => {
    const { wrapper } = await mountDashboard('ann')

    expect(checkbox(wrapper, 'Only created by me').element.checked).toBe(false)
    expect(names(wrapper)).toEqual(['Mine', 'Of Bob'])
  })

  it('shows only the grids of the user, without a new request or a change of the stored grids', async () => {
    const { wrapper, gridStore } = await mountDashboard('ann')

    await checkbox(wrapper, 'Only created by me').setValue(true)
    await flushPromises()

    expect(names(wrapper)).toEqual(['Mine'])
    expect(gridStore.grids).toEqual(active)
    expect(twobingoApi.getGridsForUser).toHaveBeenCalledTimes(1)

    await checkbox(wrapper, 'Only created by me').setValue(false)
    expect(names(wrapper)).toEqual(['Mine', 'Of Bob'])
  })

  it('combines with the archived filter', async () => {
    const { wrapper } = await mountDashboard('ann')

    await checkbox(wrapper, 'Only created by me').setValue(true)
    await checkbox(wrapper, 'Archived').setValue(true)
    await flushPromises()

    expect(names(wrapper)).toEqual(['Mine, archived'])
  })

  it('shows the empty message when the user created no grid', async () => {
    const { wrapper } = await mountDashboard('carl')

    await checkbox(wrapper, 'Only created by me').setValue(true)

    expect(names(wrapper)).toEqual([])
    expect(wrapper.find('.no-items').exists()).toBe(true)
  })

  it('does not hide the games of a guest after the logout', async () => {
    guestSession.save('guest-token', 'Annie')
    const { wrapper, userStore } = await mountDashboard('ann')
    await checkbox(wrapper, 'Only created by me').setValue(true)

    userStore.currentUser = {}
    await flushPromises()

    expect(wrapper.find('.filter-section').exists()).toBe(false)
    expect(names(wrapper)).toEqual(['Mine', 'Of Bob'])
  })
})

describe('Dashboard and a session that is over (TBBUG-022)', () => {
  const guestGrids = [{ id: 9, name: 'Guest game', creatorUsername: 'bob' }]

  // the real API service; the server knows only the guest token
  const useRealApi = async () => {
    const { twobingoApi: api } = await vi.importActual('../../services/api')
    twobingoApi.getGridsForUser.mockImplementation((...args) => api.getGridsForUser(...args))
    twobingoApi.deleteGrid.mockImplementation((...args) => api.deleteGrid(...args))
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async (_url, { headers }) =>
      headers.Authorization === 'Bearer guest-1'
        ? { ok: true, status: 200, json: async () => ({ grids: guestGrids }) }
        : { ok: false, status: 401, text: async () => JSON.stringify({ code: 'E001-invalid-token', message: 'x' }) }))
  }

  beforeEach(() => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.spyOn(console, 'log').mockImplementation(() => {})
    localStorage.clear()
    localStorage.setItem('connectionToken', 'token-1')
    twobingoApi.getGridsForUser.mockReset()
    twobingoApi.getGridsForUser.mockResolvedValue({ grids: active })
  })

  afterEach(() => {
    useToastStore().clear()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it.each([
    ['guest', 'guest-1', ['Guest game']],
    ['visitor without a token', null, []],
  ])('shows the page of a %s after a refused refresh', async (_name, guestToken, expected) => {
    if (guestToken) guestSession.save(guestToken, 'Annie')
    const { wrapper } = await mountDashboard('ann')
    expect(names(wrapper)).toEqual(['Mine', 'Of Bob'])
    await useRealApi()

    await wrapper.findAll('.button-group button')[1].trigger('click')
    await flushPromises()

    expect(names(wrapper)).toEqual(expected)
    expect(wrapper.find('.error-message').exists()).toBe(false)
    expect(wrapper.find('.loading-message').exists()).toBe(false)
    expect(wrapper.find('.button-group').exists()).toBe(false)
    expect(useToastStore().toasts).toHaveLength(1)
  })

  it('keeps no error and shows one toast after a refused deletion', async () => {
    guestSession.save('guest-1', 'Annie')
    const { wrapper, gridStore } = await mountDashboard('ann')
    await useRealApi()

    await wrapper.find('[aria-label=\'Delete the grid "Mine"\']').trigger('click')
    await wrapper.find('[aria-label=\'Yes, delete the grid "Mine"\']').trigger('click')
    await flushPromises()

    expect(names(wrapper)).toEqual(['Guest game'])
    expect(gridStore.error).toBeNull()
    expect(useToastStore().toasts).toHaveLength(1)
  })

  it('loads the games of the guest when the stored session is refused at the first load', async () => {
    guestSession.save('guest-1', 'Annie')
    await useRealApi()

    const { wrapper } = await mountDashboard()

    expect(names(wrapper)).toEqual(['Guest game'])
    expect(wrapper.find('.error-message').exists()).toBe(false)
  })

  it('clears an old error when there is nothing to load', async () => {
    const { wrapper, gridStore, userStore } = await mountDashboard()
    gridStore.error = 'old error'

    userStore.currentUser = {}
    await flushPromises()

    expect(wrapper.find('.error-message').exists()).toBe(false)
  })
})
