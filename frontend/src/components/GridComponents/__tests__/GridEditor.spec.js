import { describe, it, expect, afterEach, beforeEach, vi } from 'vitest'
import { mount, flushPromises, enableAutoUnmount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridEditor from '../GridEditor.vue'
import CellComponent from '../CellComponent.vue'
import { useGridStore } from '../../../stores/grid'
import { useToastStore } from '../../../stores/toasts'
import enUS from '../../../locales/en-US.json'
import frFR from '../../../locales/fr-FR.json'

enableAutoUnmount(afterEach)

const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRouter: () => router, useRoute: () => ({ query: {} }) }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key, params) => (params ? `${key} ${params.name}` : key) }) }))

const mountEditor = (selectedGrid = null) => {
  const pinia = createTestingPinia({
    createSpy: vi.fn,
    initialState: { user: { currentUser: { username: 'ann' } }, grid: { selectedGrid } },
  })
  const wrapper = mount(GridEditor, { attachTo: document.body, global: { plugins: [pinia], stubs: { CellComponent: true } } })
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

    expect(wrapper.find('.error-message').text()).toBe('gridEditor.errors.nameRequired')
    expect(gridStore.createGrid).not.toHaveBeenCalled()
    expect(toastStore.error).not.toHaveBeenCalled()
  })

  it('asks for at least one cell, with a translated message', async () => {
    const { wrapper, gridStore } = mountEditor()
    await wrapper.find('#grid-name').setValue('My grid')

    await wrapper.find('button.primary').trigger('click')

    expect(wrapper.find('.error-message').text()).toBe('gridEditor.errors.cellsRequired')
    expect(gridStore.createGrid).not.toHaveBeenCalled()
  })
})

describe('GridEditor form (TB-11)', () => {
  it('announces the validation error', async () => {
    const { wrapper } = mountEditor()

    await wrapper.find('form').trigger('submit')

    expect(wrapper.find('.error-message').attributes('role')).toBe('alert')
  })

  it('does not submit the form when the creator cancels', async () => {
    router.push.mockClear()
    const { wrapper, gridStore } = mountEditor()
    await fillGrid(wrapper)

    await wrapper.find('form button[type="button"]').trigger('click')

    expect(gridStore.createGrid).not.toHaveBeenCalled()
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('gives each cell its position', () => {
    const { wrapper } = mountEditor()

    const cells = wrapper.findAllComponents({ name: 'CellComponent' })
    expect(cells.map((cell) => cell.props('position'))).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9])
  })
})

describe('Text limits (TB-19)', () => {
  it('limits the grid name and description like the backend', () => {
    const { wrapper } = mountEditor()

    expect(wrapper.find('#grid-name').attributes('maxlength')).toBe('255')
    expect(wrapper.find('#grid-description').attributes('maxlength')).toBe('1000')
  })

  it('limits the cell content like the backend', () => {
    const wrapper = mount(CellComponent, {
      props: { data: { content: 'a', position: 1 } },
      global: { plugins: [createTestingPinia({ createSpy: vi.fn })] },
    })

    expect(wrapper.find('.content-input').attributes('maxlength')).toBe('1000')
  })
})

describe('GridEditor translations', () => {
  const keys = (obj, prefix = '') => Object.entries(obj).flatMap(([key, value]) =>
    typeof value === 'object' ? keys(value, `${prefix}${key}.`) : [`${prefix}${key}`])

  it('has the same gridEditor texts in English and French', () => {
    expect(keys(frFR.gridEditor).sort()).toEqual(keys(enUS.gridEditor).sort())
  })

  it('has a text for every validation error', () => {
    for (const locale of [enUS, frFR]) {
      for (const key of ['nameRequired', 'sizeRange', 'cellsRequired']) {
        expect(locale.gridEditor.errors[key]).toBeTruthy()
      }
    }
  })
})
