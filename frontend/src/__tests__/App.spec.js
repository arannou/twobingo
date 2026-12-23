import { describe, it, expect, afterEach, vi } from 'vitest'
import { nextTick, reactive } from 'vue'
import { mount, enableAutoUnmount, RouterLinkStub } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createI18n } from 'vue-i18n'
import App from '../App.vue'
import LoadingScreen from '../components/LoadingScreen.vue'
import { useNotificationStore } from '../stores/notifications'
import { useServerStore } from '../stores/server'
import enUS from '../locales/en-US.json'
import frFR from '../locales/fr-FR.json'

const route = reactive({ name: 'Dashboard' })
vi.mock('vue-router', () => ({ useRoute: () => route }))

enableAutoUnmount(afterEach)

const mountApp = () => {
  vi.spyOn(console, 'log').mockImplementation(() => {})
  const i18n = createI18n({ legacy: false, locale: 'en-US', messages: { 'en-US': enUS, 'fr-FR': frFR } })
  return mount(App, {
    attachTo: document.body,
    global: {
      plugins: [createTestingPinia({ createSpy: vi.fn }), i18n],
      stubs: { RouterLink: RouterLinkStub, RouterView: { template: '<input class="page">' }, UserThumbnail: true, NotificationDisplay: true },
    },
  })
}

describe('App header (TB-11)', () => {
  afterEach(() => localStorage.clear())

  it('keeps the page language in sync with the selected language', async () => {
    const wrapper = mountApp()
    const select = wrapper.find('select')
    expect(document.documentElement.lang).toBe('en-US')
    expect(select.attributes('aria-label')).toBe('Language')

    await select.setValue('fr-FR')

    expect(document.documentElement.lang).toBe('fr-FR')
    expect(select.attributes('aria-label')).toBe('Langue')
  })

  it('uses the stored language at first load', async () => {
    localStorage.setItem('locale', 'fr-FR')

    const wrapper = mountApp()
    await wrapper.vm.$nextTick()

    expect(document.documentElement.lang).toBe('fr-FR')
  })

  it('has a link to the dashboard in the title', () => {
    expect(mountApp().find('h1').findComponent(RouterLinkStub).props('to')).toBe('/')
  })
})

describe('Server that starts again after a pause (TB-26)', () => {
  // the refs of the store are shared by all the tests
  afterEach(() => {
    Object.assign(useServerStore(), { isStarting: false, isSlow: false, isUnavailable: false })
    route.name = 'Dashboard'
  })

  it('wakes the server up, and displays the page when it answers', async () => {
    const wrapper = mountApp()
    const server = useServerStore()
    expect(server.startApp).toHaveBeenCalledTimes(1)

    server.isStarting = true
    await nextTick()
    expect(wrapper.find('.page').exists()).toBe(false)
    // no flash of the loading screen when the server is already running
    expect(wrapper.findComponent(LoadingScreen).exists()).toBe(false)
    server.isSlow = true
    await nextTick()
    expect(wrapper.find('[role="status"] h2').text()).toBe('The server is starting')

    Object.assign(server, { isStarting: false, isSlow: false })
    await nextTick()
    expect(wrapper.find('.page').exists()).toBe(true)
    expect(wrapper.findComponent(LoadingScreen).exists()).toBe(false)
  })

  it('keeps the page and its focus behind the loading screen', async () => {
    const wrapper = mountApp()
    const page = wrapper.find('.page')
    await page.setValue('typed text')
    page.element.focus()
    expect(wrapper.find('.app').attributes()).not.toHaveProperty('inert')

    useServerStore().isSlow = true
    await nextTick()
    expect(wrapper.find('.app').attributes()).toHaveProperty('inert')
    page.element.blur()
    useServerStore().isSlow = false
    await nextTick()
    await nextTick()

    expect(wrapper.find('.page').element.value).toBe('typed text')
    expect(document.activeElement).toBe(page.element)
  })

  it('can try again when the server does not answer', async () => {
    const wrapper = mountApp()
    useServerStore().isUnavailable = true
    await nextTick()

    expect(wrapper.find('[role="alert"]').text()).toContain('The server does not answer')
    await wrapper.find('.loading-screen button').trigger('click')

    expect(useServerStore().retry).toHaveBeenCalled()
  })

  it('opens the real-time connection on the play page only', async () => {
    mountApp()
    const notifications = useNotificationStore()
    expect(notifications.start).not.toHaveBeenCalled()

    route.name = 'GridPlayer'
    await nextTick()
    expect(notifications.start).toHaveBeenCalledTimes(1)

    notifications.stop.mockClear()
    route.name = 'Dashboard'
    await nextTick()
    expect(notifications.stop).toHaveBeenCalledTimes(1)
  })
})
