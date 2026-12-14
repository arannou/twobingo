import { describe, it, expect, beforeEach, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import JoinGrid from '../JoinGrid.vue'
import { useGridStore } from '../../../stores/grid'
import { useUserStore } from '../../../stores/user'
import { useNotificationStore } from '../../../stores/notifications'

const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRouter: () => router }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

const mountJoin = (currentUser = {}) => {
  const pinia = createTestingPinia({ createSpy: vi.fn, initialState: { user: { currentUser } } })
  const gridStore = useGridStore(pinia)
  const userStore = useUserStore(pinia)
  const notificationStore = useNotificationStore(pinia)
  const wrapper = mount(JoinGrid, { props: { shareURL: 'share-1' }, global: { plugins: [pinia] } })
  return { wrapper, gridStore, userStore, notificationStore }
}

describe('JoinGrid', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    router.push.mockClear()
  })

  it('lets an anonymous player join with a pseudo and keeps the guest token', async () => {
    const { wrapper, gridStore, notificationStore } = mountJoin()
    gridStore.joinGrid.mockResolvedValue({ gridId: 7, pseudo: 'Toto', status: 'APPROVED', guestToken: 'guest-1' })

    expect(wrapper.text()).toContain('joinGrid.joinAsGuest')
    await wrapper.find('#join-pseudo').setValue('Toto')
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(gridStore.joinGrid).toHaveBeenCalledWith('share-1', 'Toto')
    expect(localStorage.getItem('twobingo:guestToken')).toBe('guest-1')
    expect(localStorage.getItem('twobingo:guestPseudo')).toBe('Toto')
    expect(notificationStore.reconnect).toHaveBeenCalled()
    expect(router.push).toHaveBeenCalledWith({ name: 'GridPlayer', params: { gridId: 7 } })
  })

  it('suggests the username to a registered user', () => {
    const { wrapper } = mountJoin({ username: 'ann' })

    expect(wrapper.find('#join-pseudo').element.value).toBe('ann')
    expect(wrapper.text()).toContain('joinGrid.join')
    expect(wrapper.text()).not.toContain('joinGrid.orUseAccount')
  })

  it('suggests the last guest pseudo to an anonymous player', () => {
    localStorage.setItem('twobingo:guestPseudo', 'Toto')

    const { wrapper } = mountJoin()

    expect(wrapper.find('#join-pseudo').element.value).toBe('Toto')
  })

  it('shows the pending message and stays on the page in approval mode', async () => {
    const { wrapper, gridStore } = mountJoin({ username: 'ann' })
    gridStore.joinGrid.mockResolvedValue({ gridId: 7, pseudo: 'ann', status: 'PENDING' })

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('joinGrid.pending')
    expect(router.push).not.toHaveBeenCalled()
  })

  it('shows the error when the pseudo is already used', async () => {
    const { wrapper, gridStore } = mountJoin({ username: 'ann' })
    gridStore.joinGrid.mockRejectedValue(new Error('This pseudo is already used in this grid'))

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').text()).toContain('already used')
    expect(localStorage.getItem('twobingo:guestToken')).toBeNull()
  })
})
