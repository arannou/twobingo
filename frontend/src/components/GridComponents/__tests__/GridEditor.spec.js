import { describe, it, expect, beforeEach, vi } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridEditor from '../GridEditor.vue'
import { useGridStore } from '../../../stores/grid'
import { useToastStore } from '../../../stores/toasts'

const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRouter: () => router, useRoute: () => ({ query: {} }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key, params) => (params ? `${key} ${params.name}` : key) }) }))

const mountEditor = (selectedGrid = null) => {
  const pinia = createTestingPinia({
    createSpy: vi.fn,
    initialState: { user: { currentUser: { username: 'ann' } }, grid: { selectedGrid } },
  })
  const wrapper = mount(GridEditor, { global: { plugins: [pinia], stubs: { CellComponent: true } } })
  return { wrapper, gridStore: useGridStore(pinia), toastStore: useToastStore(pinia) }
}

const fillGrid = async (wrapper, name = 'My grid') => {
  await wrapper.find('#grid-name').setValue(name)
  wrapper.vm.editedGrid.cells = [{ content: 'a', position: 1 }]
}

describe('GridEditor toasts (TB-12)', () => {
  beforeEach(() => {
    router.push.mockClear()
  })

  it('shows a success toast and goes home after creating a grid', async () => {
    const { wrapper, gridStore, toastStore } = mountEditor()
    gridStore.createGrid.mockResolvedValue({ id: 1 })
    await fillGrid(wrapper)

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(toastStore.success).toHaveBeenCalledWith('toast.gridCreated My grid')
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('shows an error toast and stays on the page when creating fails', async () => {
    const { wrapper, gridStore, toastStore } = mountEditor()
    gridStore.createGrid.mockRejectedValue(new Error('Server error'))
    await fillGrid(wrapper)

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(toastStore.error).toHaveBeenCalledWith('Server error')
    expect(toastStore.success).not.toHaveBeenCalled()
    expect(router.push).not.toHaveBeenCalled()
  })

  it('shows a success toast after saving an existing grid', async () => {
    const grid = { id: 7, name: 'Old', creatorUsername: 'ann', color: 'Blue', joinMode: 'OPEN', size: 3,
      cells: [{ content: 'a', position: 1 }] }
    const { wrapper, gridStore, toastStore } = mountEditor(grid)
    gridStore.updateGrid.mockResolvedValue(grid)
    await wrapper.find('#grid-name').setValue('New name')

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(gridStore.updateGrid).toHaveBeenCalled()
    expect(toastStore.success).toHaveBeenCalledWith('toast.gridUpdated New name')
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('shows an error toast when saving fails (the store throws the message text)', async () => {
    const grid = { id: 7, name: 'Old', creatorUsername: 'ann', color: 'Blue', joinMode: 'OPEN', size: 3,
      cells: [{ content: 'a', position: 1 }] }
    const { wrapper, gridStore, toastStore } = mountEditor(grid)
    gridStore.updateGrid.mockRejectedValue('This grid is archived.')

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(toastStore.error).toHaveBeenCalledWith('This grid is archived.')
    expect(router.push).not.toHaveBeenCalled()
  })

  it('keeps validation errors in the form, without a toast', async () => {
    const { wrapper, gridStore, toastStore } = mountEditor()

    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    expect(wrapper.find('.error-message').exists()).toBe(true)
    expect(gridStore.createGrid).not.toHaveBeenCalled()
    expect(toastStore.error).not.toHaveBeenCalled()
  })
})
