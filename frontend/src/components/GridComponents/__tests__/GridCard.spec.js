import { describe, it, expect, afterEach, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridCard from '../GridCard.vue'
import { useGridStore } from '../../../stores/grid'
import { useToastStore } from '../../../stores/toasts'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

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

describe('GridCard accessibility (TB-11)', () => {
  let wrapper
  const mountAttached = () => {
    const pinia = createTestingPinia({
      createSpy: vi.fn, initialState: { user: { currentUser: { username: 'ann' } } },
    })
    wrapper = mount(GridCard, { props: { grid: grid(false) }, attachTo: document.body, global: { plugins: [pinia] } })
    return wrapper
  }

  afterEach(() => {
    wrapper.unmount()
    vi.useRealTimers()
  })

  it('names every action with the grid', () => {
    mountAttached()

    expect(wrapper.findAll('.icon-group button').map((button) => button.attributes('aria-label'))).toEqual(
      ['play', 'share', 'edit', 'delete', 'archive'].map((action) => `gridCard.actions.${action} My grid`))
  })

  it.each([['English', enUS], ['French', frFR]])('keeps the visible text in the button names in %s', (_, texts) => {
    const { actions } = texts.gridCard
    expect(actions.play).toContain(texts.verb.play)
    expect(actions.archive).toContain(texts.verb.archive)
    expect(actions.unarchive).toContain(texts.verb.unarchive)
    expect(actions.confirmDelete).toContain(texts.answer.yes)
    expect(actions.cancelDelete).toContain(texts.answer.no)
  })

  it('moves the focus into the delete confirmation and blocks the card behind', async () => {
    mountAttached()
    expect(wrapper.find('[inert]').exists()).toBe(false)

    await wrapper.find('button[title="verb.delete"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('.confirm-delete').element.contains(document.activeElement)).toBe(true)
    expect(wrapper.find('[inert] .icon-group').exists()).toBe(true)
    expect(wrapper.find('[inert] .confirm-delete').exists()).toBe(false)
  })

  it.each([
    ['No', (card) => card.findAll('.confirm-delete button')[1].trigger('click')],
    ['Escape', (card) => card.find('.confirm-delete button').trigger('keydown', { key: 'Escape' })],
  ])('closes the confirmation with %s and gives the focus back to the delete button', async (_, cancel) => {
    mountAttached()
    await wrapper.find('button[title="verb.delete"]').trigger('click')
    await flushPromises()

    await cancel(wrapper)
    await flushPromises()

    expect(wrapper.find('.confirm-delete').exists()).toBe(false)
    expect(wrapper.find('[inert]').exists()).toBe(false)
    expect(document.activeElement).toBe(wrapper.find('button[title="verb.delete"]').element)
    expect(useGridStore().deleteGrid).not.toHaveBeenCalled()
  })

  it.each([
    ['success', () => Promise.resolve(), '[role="status"]'],
    ['failure', () => Promise.reject(new Error('denied')), '[role="alert"]'],
  ])('announces the copy %s, then hides it', async (result, writeText, region) => {
    vi.useFakeTimers()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.stubGlobal('navigator', { clipboard: { writeText } })
    mountAttached()

    await wrapper.find('.share-button').trigger('click')
    await flushPromises()
    vi.unstubAllGlobals()
    expect(wrapper.find(region).text()).toContain(`gridCard.copy${result === 'success' ? 'Success' : 'Failure'}`)

    vi.advanceTimersByTime(4000)
    await flushPromises()
    expect(wrapper.find('.confirmation').exists()).toBe(false)
  })
})
