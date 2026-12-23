import { describe, it, expect, afterEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount, RouterLinkStub } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import Login from '../Login.vue'
import { useUserStore } from '../../../stores/user'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

enableAutoUnmount(afterEach)

const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRouter: () => router, useRoute: () => ({ query: {} }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

const mountLogin = async (mode) => {
  const pinia = createTestingPinia({ createSpy: vi.fn })
  const userStore = useUserStore(pinia)
  userStore.getLoggedUser.mockResolvedValue(null)
  const wrapper = mount(Login, {
    props: { mode },
    attachTo: document.body,
    global: { plugins: [pinia], stubs: { RouterLink: RouterLinkStub } },
  })
  await flushPromises()
  return { wrapper, userStore }
}

describe('Login (TB-19)', () => {
  it('links the password rule to the password input on the register form', async () => {
    const { wrapper } = await mountLogin('register')

    const hintId = wrapper.find('input[name="password"]').attributes('aria-describedby')
    expect(wrapper.find(`#${hintId}`).text()).toBe('login.passwordHint')
  })

  it('has a password rule text in English and French', () => {
    expect(enUS.login.passwordHint).toContain('8')
    expect(frFR.login.passwordHint).toContain('8')
  })

  it('limits the username but never the passwords on the register form', async () => {
    const { wrapper } = await mountLogin('register')

    expect(wrapper.find('input[name="username"]').attributes('maxlength')).toBe('255')
    for (const input of wrapper.findAll('input[type="password"]')) {
      expect(input.attributes('maxlength')).toBeUndefined()
    }
  })

  it('has no limit and no password hint on the login form', async () => {
    const { wrapper } = await mountLogin('login')

    expect(wrapper.findAll('input')).toHaveLength(2)
    expect(wrapper.find('[maxlength]').exists()).toBe(false)
    expect(wrapper.find('#password-hint').exists()).toBe(false)
  })

  it('shows the server error and stays on the page when the password is refused', async () => {
    router.push.mockClear()
    const { wrapper, userStore } = await mountLogin('register')
    userStore.register.mockImplementation(async () => { userStore.error = 'Too weak' })

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').text()).toBe('Too weak')
    expect(router.push).not.toHaveBeenCalled()
  })
})

describe('Login form (TB-11)', () => {
  it.each(['login', 'register'])('has a visible label for every input of the %s form', async (mode) => {
    localStorage.setItem('twobingo:guestToken', 'guest-1')
    const { wrapper } = await mountLogin(mode)
    localStorage.clear()

    for (const input of wrapper.findAll('input')) {
      expect(input.element.labels).toHaveLength(1)
      expect(input.element.labels[0].textContent.trim()).not.toBe('')
    }
  })

  it('tells the browser which password it is', async () => {
    const login = await mountLogin('login')
    const register = await mountLogin('register')

    expect(login.wrapper.find('input[type="password"]').attributes('autocomplete')).toBe('current-password')
    for (const input of register.wrapper.findAll('input[type="password"]')) {
      expect(input.attributes('autocomplete')).toBe('new-password')
    }
  })

  it('logs in when the form is submitted, and goes home', async () => {
    router.push.mockClear()
    const { wrapper, userStore } = await mountLogin('login')
    await wrapper.find('input[name="username"]').setValue('ann')
    await wrapper.find('input[name="password"]').setValue('secret')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(userStore.login).toHaveBeenCalledWith('ann', 'secret')
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('sends the form once while the request runs, and again after it failed', async () => {
    const { wrapper, userStore } = await mountLogin('login')
    let answer
    userStore.login.mockImplementation(() => new Promise((resolve) => { answer = resolve }))

    await wrapper.find('form').trigger('submit')
    await wrapper.find('form').trigger('submit')
    expect(userStore.login).toHaveBeenCalledTimes(1)

    userStore.error = 'Wrong password'
    answer()
    await flushPromises()
    expect(wrapper.find('.error-message').attributes('role')).toBe('alert')

    await wrapper.find('form').trigger('submit')
    expect(userStore.login).toHaveBeenCalledTimes(2)
  })

  it('does not submit when the user cancels', async () => {
    const { wrapper, userStore } = await mountLogin('login')

    await wrapper.find('button[type="button"]').trigger('click')

    expect(userStore.login).not.toHaveBeenCalled()
  })
})
