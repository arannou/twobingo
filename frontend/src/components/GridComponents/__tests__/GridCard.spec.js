import { describe, it, expect, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridCard from '../GridCard.vue'
import { useGridStore } from '../../../stores/grid'
import { useToastStore } from '../../../stores/toasts'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key, params) => (params ? `${key} ${params.name}` : key) }) }))

const mountCard = (grid, currentUser = { username: 'ann' }) => {
  const pinia = createTestingPinia({ createSpy: vi.fn, initialState: { user: { currentUser } } })
  return mount(GridCard, { props: { grid }, global: { plugins: [pinia] } })
}

const grid = (isArchived) => ({ id: 1, name: 'My grid', creatorUsername: 'ann', shareURL: 'share-1', isArchived })

describe('GridCard', () => {
  it('shows the edit button for a grid that is not archived', () => {
    const wrapper = mountCard(grid(false))

    expect(wrapper.find('.edit-button').exists()).toBe(true)
  })

  it('hides the edit button for an archived grid (TBBUG-010)', () => {
    const wrapper = mountCard(grid(true))

    expect(wrapper.find('.edit-button').exists()).toBe(false)
    // the creator can still unarchive it
    expect(wrapper.text()).toContain('verb.unarchive')
  })

  it('hides the edit button for an anonymous player', () => {
    const wrapper = mountCard(grid(false), {})

    expect(wrapper.find('.edit-button').exists()).toBe(false)
  })

  it('shows a pending badge and no play nor edit button for a pending player (TBBUG-008)', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'PENDING' })

    expect(wrapper.find('.pending-badge').exists()).toBe(true)
    expect(wrapper.find('.pending-message').exists()).toBe(true)
    expect(wrapper.find('.play-button').exists()).toBe(false)
    expect(wrapper.find('.edit-button').exists()).toBe(false)
  })

  it('shows a removed badge and no play button for a kicked player', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'KICKED' })

    expect(wrapper.find('.kicked-badge').exists()).toBe(true)
    expect(wrapper.find('.play-button').exists()).toBe(false)
  })

  it('shows a banned badge and no play nor edit button for a banned player (TB-22)', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'BANNED' })

    expect(wrapper.find('.banned-badge').exists()).toBe(true)
    expect(wrapper.find('.kicked-badge').exists()).toBe(false)
    expect(wrapper.find('.play-button').exists()).toBe(false)
    expect(wrapper.find('.edit-button').exists()).toBe(false)
  })

  it('shows the play button for an approved player', () => {
    const wrapper = mountCard({ ...grid(false), creatorUsername: 'bob', participationStatus: 'APPROVED' })

    expect(wrapper.find('.play-button').exists()).toBe(true)
    // only the creator can edit the grid (decision 2026-12-22 #2)
    expect(wrapper.find('.edit-button').exists()).toBe(false)
    expect(wrapper.find('.pending-badge').exists()).toBe(false)
  })

  describe('toasts (TB-12)', () => {
    it('shows a success toast after archiving a grid', async () => {
      const wrapper = mountCard(grid(false))
      useGridStore().setArchived.mockResolvedValue({})

      await wrapper.find('.icon-group button:last-child').trigger('click')
      await flushPromises()

      expect(useGridStore().setArchived).toHaveBeenCalledWith(1, true)
      expect(useToastStore().success).toHaveBeenCalledWith('toast.gridArchived My grid')
    })

    it('shows a success toast after unarchiving a grid', async () => {
      const wrapper = mountCard(grid(true))
      useGridStore().setArchived.mockResolvedValue({})

      await wrapper.find('.icon-group button:last-child').trigger('click')
      await flushPromises()

      expect(useToastStore().success).toHaveBeenCalledWith('toast.gridUnarchived My grid')
    })

    it('shows an error toast when archiving fails', async () => {
      const wrapper = mountCard(grid(false))
      useGridStore().setArchived.mockRejectedValue(new Error('Only the creator can do this.'))

      await wrapper.find('.icon-group button:last-child').trigger('click')
      await flushPromises()

      expect(useToastStore().error).toHaveBeenCalledWith('Only the creator can do this.')
      expect(wrapper.find('.error-message').exists()).toBe(false)
    })

    it('shows a success toast after deleting a grid', async () => {
      const wrapper = mountCard(grid(false))
      useGridStore().deleteGrid.mockResolvedValue(true)

      await wrapper.find('button[title="verb.delete"]').trigger('click')
      await wrapper.find('.confirm-delete button').trigger('click')
      await flushPromises()

      expect(useGridStore().deleteGrid).toHaveBeenCalledWith(1)
      expect(useToastStore().success).toHaveBeenCalledWith('toast.gridDeleted My grid')
    })

    it('shows an error toast and closes the confirmation when deleting fails', async () => {
      const wrapper = mountCard(grid(false))
      useGridStore().deleteGrid.mockRejectedValue(new Error('Server error'))

      await wrapper.find('button[title="verb.delete"]').trigger('click')
      await wrapper.find('.confirm-delete button').trigger('click')
      await flushPromises()

      expect(useToastStore().error).toHaveBeenCalledWith('Server error')
      expect(wrapper.find('.confirm-delete').exists()).toBe(false)
    })
  })
})
