import { describe, it, expect, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import Login from '../Login.vue'
import { useUserStore } from '../../../stores/user'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRouter: () => router, useRoute: () => ({ query: {} }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

const mountLogin = async (mode) => {
  const pinia = createTestingPinia({ createSpy: vi.fn })
  const userStore = useUserStore(pinia)
  userStore.getLoggedUser.mockResolvedValue(null)
  const wrapper = mount(Login, { props: { mode }, global: { plugins: [pinia] } })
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
