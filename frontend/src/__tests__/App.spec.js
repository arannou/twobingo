import { describe, it, expect, afterEach, vi } from 'vitest'
import { mount, enableAutoUnmount, RouterLinkStub } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createI18n } from 'vue-i18n'
import App from '../App.vue'
import enUS from '../locales/en-US.json'
import frFR from '../locales/fr-FR.json'

vi.mock('vue-router', () => ({ useRoute: () => ({ path: '/' }) }))

enableAutoUnmount(afterEach)

const mountApp = () => {
  vi.spyOn(console, 'log').mockImplementation(() => {})
  const i18n = createI18n({ legacy: false, locale: 'en-US', messages: { 'en-US': enUS, 'fr-FR': frFR } })
  return mount(App, {
    global: {
      plugins: [createTestingPinia({ createSpy: vi.fn }), i18n],
      stubs: { RouterLink: RouterLinkStub, RouterView: true, UserThumbnail: true, NotificationDisplay: true },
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
