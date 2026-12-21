import { describe, it, expect, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import NotificationDisplay from '../NotificationDisplay.vue'
import { useToastStore } from '../../stores/toasts'

vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

describe('NotificationDisplay (TB-12)', () => {
  const mountDisplay = () => {
    const pinia = createPinia()
    setActivePinia(pinia)
    const wrapper = mount(NotificationDisplay, { global: { plugins: [pinia] } })
    return { wrapper, store: useToastStore() }
  }

  it('shows the toasts of the store with their type', async () => {
    const { wrapper, store } = mountDisplay()

    store.success('Grid saved')
    store.error('Server error')
    await wrapper.vm.$nextTick()

    const toasts = wrapper.findAll('.toast')
    expect(toasts).toHaveLength(2)
    expect(toasts[0].classes()).toContain('toast-success')
    expect(toasts[0].text()).toContain('Grid saved')
    expect(toasts[1].classes()).toContain('toast-error')
    expect(toasts[1].attributes('role')).toBe('alert')
  })

  it('removes a toast when its close button is clicked', async () => {
    const { wrapper, store } = mountDisplay()
    store.success('Grid saved', 0)
    await wrapper.vm.$nextTick()

    await wrapper.find('.toast-close').trigger('click')

    expect(store.toasts).toHaveLength(0)
    expect(wrapper.findAll('.toast')).toHaveLength(0)
  })
})
