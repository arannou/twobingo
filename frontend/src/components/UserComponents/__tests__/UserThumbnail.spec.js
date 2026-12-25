import { describe, it, expect, afterEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount, RouterLinkStub } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import UserThumbnail from '../UserThumbnail.vue'
import { useUserStore } from '../../../stores/user'

const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRouter: () => router }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

enableAutoUnmount(afterEach)

const mountThumbnail = (currentUser = {}) => {
  const pinia = createTestingPinia({ createSpy: vi.fn, initialState: { user: { currentUser } } })
  const wrapper = mount(UserThumbnail, {
    attachTo: document.body,
    global: { plugins: [pinia], stubs: { RouterLink: RouterLinkStub } },
  })
  return { wrapper, toggle: wrapper.find('.dropdown-toggle'), menu: wrapper.find('.dropdown-menu') }
}

describe('UserThumbnail menu (TB-11)', () => {
  it('tells if the menu is open and which element it controls', async () => {
    const { toggle, menu } = mountThumbnail()

    expect(toggle.attributes('aria-label')).toBe('userThumbnail.menu')
    expect(toggle.attributes('aria-controls')).toBe(menu.attributes('id'))
    expect(toggle.attributes('aria-expanded')).toBe('false')
    expect(menu.isVisible()).toBe(false)

    await toggle.trigger('click')
    expect(toggle.attributes('aria-expanded')).toBe('true')
    expect(menu.isVisible()).toBe(true)
  })

  it('closes with Escape and gives the focus back to the toggle', async () => {
    const { wrapper, toggle, menu } = mountThumbnail({ username: 'ann' })
    await toggle.trigger('click')
    const logout = wrapper.find('.dropdown-item:not(:disabled)')
    logout.element.focus()

    await logout.trigger('keydown', { key: 'Escape' })

    expect(menu.isVisible()).toBe(false)
    expect(document.activeElement).toBe(toggle.element)
  })

  it('has real links to the login and register pages for a guest', () => {
    const { wrapper } = mountThumbnail()

    expect(wrapper.findAllComponents(RouterLinkStub).map((link) => link.props('to'))).toEqual(['/login', '/register'])
  })

  it('shows the pages that do not exist yet as disabled buttons', () => {
    const { wrapper } = mountThumbnail({ username: 'ann' })

    expect(wrapper.findAll('button.dropdown-item:disabled').map((item) => item.text()))
      .toEqual(['userThumbnail.profile', 'userThumbnail.settings'])
  })

  it('links to the cleanup page for the admin (TB-16)', () => {
    const { wrapper } = mountThumbnail({ username: 'root', admin: true })

    expect(wrapper.findAllComponents(RouterLinkStub).map((link) => link.props('to'))).toEqual(['/admin/cleanup'])
  })

  it.each([{ username: 'ann', admin: false }, { username: 'ann' }, {}])('has no cleanup link for %o (TB-16)', (user) => {
    const { wrapper } = mountThumbnail(user)

    expect(wrapper.text()).not.toContain('userThumbnail.cleanup')
  })

  it('logs out and goes home', async () => {
    const { wrapper, toggle } = mountThumbnail({ username: 'ann' })
    useUserStore().logout.mockResolvedValue()
    await toggle.trigger('click')

    await wrapper.find('.dropdown-item:not(:disabled)').trigger('click')
    await flushPromises()

    expect(useUserStore().logout).toHaveBeenCalledTimes(1)
    expect(router.push).toHaveBeenCalledWith('/')
  })
})

describe('UserThumbnail avatar (TBBUG-015)', () => {
  it.each(['butter', 'coral', 'lila', 'mint', 'peach', 'sky'])('uses a URL that works on every page for %s', (name) => {
    const { wrapper } = mountThumbnail({ username: 'ann', avatarImagePath: `${name}.svg` })

    expect(wrapper.find('img').attributes('src')).toMatch(/^(\/|data:)/)
  })

  it.each([undefined, 'unknown.svg'])('shows the placeholder for the avatar %s', (avatarImagePath) => {
    const { wrapper } = mountThumbnail({ username: 'ann', avatarImagePath })

    expect(wrapper.find('img').exists()).toBe(false)
    expect(wrapper.find('.profile-placeholder').attributes('aria-hidden')).toBe('true')
  })
})
