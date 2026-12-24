import { describe, it, expect, beforeEach, afterEach, vi } from 'vitest'
import { mount, enableAutoUnmount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createI18n } from 'vue-i18n'
import App from '../../../App.vue'
import { useUserStore } from '../../../stores/user'
import router from '../../../router'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

// the static pages and the footer (TB-17), with the real router and texts

enableAutoUnmount(afterEach)

const openPage = async (path, { username = null, locale = 'en-US' } = {}) => {
  await router.push(path)
  const i18n = createI18n({ legacy: false, locale, messages: { 'en-US': enUS, 'fr-FR': frFR } })
  const pinia = createTestingPinia({
    createSpy: vi.fn,
    initialState: { user: { currentUser: username ? { username, avatarImagePath: 'mint.svg' } : {} } },
  })
  useUserStore(pinia).getLoggedUser.mockResolvedValue(null)
  const wrapper = mount(App, { global: { plugins: [pinia, router, i18n] } })
  await flushPromises()
  return wrapper
}

const footerLinks = (wrapper) => wrapper.findAll('footer nav a').map((a) => [a.text(), a.attributes('href')])

describe('Static pages and footer (TB-17)', () => {
  beforeEach(() => {
    localStorage.clear()
    vi.spyOn(console, 'log').mockImplementation(() => {})
    vi.spyOn(console, 'warn').mockImplementation(() => {})
    // jsdom cannot scroll
    vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  })

  it.each([
    ['a visitor', '/', null],
    ['a visitor on the login page', '/login', null],
    ['a logged-in user', '/', 'ann'],
    ['a logged-in user on a static page', '/legal', 'ann'],
  ])('shows the footer to %s', async (_, path, username) => {
    const wrapper = await openPage(path, { username })

    expect(wrapper.find('footer nav').attributes('aria-label')).toBe('Information about the site')
    expect(footerLinks(wrapper)).toEqual([
      ['About', '/about'], ['Legal notice', '/legal'], ['Contact', '/contact'],
    ])
  })

  it('opens a page from the footer, at its top', async () => {
    const wrapper = await openPage('/')

    await wrapper.find('footer a[href="/legal"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('main h2').text()).toBe('Legal notice')
    expect(window.scrollTo).toHaveBeenCalled()
  })

  it.each([
    ['/about', 'en-US', 'About Twobingo', 'A bingo without numbers'],
    ['/about', 'fr-FR', 'À propos de Twobingo', 'Un bingo sans numéros'],
    ['/legal', 'en-US', 'Legal notice', '[HOSTING_PROVIDER]'],
    ['/legal', 'fr-FR', 'Mentions légales', '[HOSTING_PROVIDER]'],
    ['/contact', 'en-US', 'Contact', '[CONTACT_EMAIL]'],
    ['/contact', 'fr-FR', 'Contact', '[CONTACT_EMAIL]'],
  ])('displays %s in %s', async (path, locale, title, text) => {
    const wrapper = await openPage(path, { locale })
    const main = wrapper.find('main')

    expect(main.find('h2').text()).toBe(title)
    expect(main.text()).toContain(text)
    // a missing text is displayed as its key, with a warning
    expect(main.text()).not.toContain('staticPages.')
    expect(console.warn).not.toHaveBeenCalled()
  })

  it('names the publisher without a name', async () => {
    expect((await openPage('/legal')).find('main').text()).toContain('"The publisher"')
  })

  it('has no broken link for the contact address', async () => {
    expect((await openPage('/contact')).find('main a').exists()).toBe(false)
  })
})
