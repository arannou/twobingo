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

describe('GridEditor cell order (TB-20)', () => {
  const existingGrid = (overrides = {}) => ({ id: 7, name: 'Old', creatorUsername: 'ann', color: 'Blue',
    joinMode: 'OPEN', size: 3, cells: [{ content: 'a', position: 1 }], ...overrides })

  it('is fixed by default, with a label, and submits the default value', async () => {
    const { wrapper, gridStore } = mountEditor()
    gridStore.createGrid.mockResolvedValue({ id: 1 })
    await fillGrid(wrapper)

    expect(wrapper.find('label[for="grid-cell-order"]').text()).toBe('gridEditor.cellOrder')
    expect(wrapper.find('#grid-cell-order').element.value).toBe('FIXED')
    await wrapper.find('form').trigger('submit')

    expect(gridStore.createGrid).toHaveBeenCalledWith(expect.objectContaining({ cellOrder: 'FIXED' }))
  })

  it('submits the chosen order', async () => {
    const { wrapper, gridStore } = mountEditor()
    gridStore.createGrid.mockResolvedValue({ id: 1 })
    await fillGrid(wrapper)

    await wrapper.find('#grid-cell-order').setValue('RANDOM')
    await wrapper.find('form').trigger('submit')

    expect(gridStore.createGrid).toHaveBeenCalledWith(expect.objectContaining({ cellOrder: 'RANDOM' }))
  })

  it('loads a random grid, previews it in the fixed order and saves a change', async () => {
    const cells = [1, 2, 3, 4, 5, 6, 7, 8, 9].map((n) => ({ id: n, position: n, content: 'c' + n }))
    const { wrapper, gridStore } = mountEditor(existingGrid({
      cells, cellOrder: 'RANDOM', displayOrder: [9, 8, 7, 6, 5, 4, 3, 2, 1] }))
    gridStore.updateGrid.mockResolvedValue({ id: 7 })
    await flushPromises()

    expect(wrapper.find('#grid-cell-order').element.value).toBe('RANDOM')
    expect(wrapper.findAllComponents({ name: 'CellComponent' }).map((cell) => cell.props('data').id))
      .toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9])

    await wrapper.find('#grid-cell-order').setValue('FIXED')
    await wrapper.find('form').trigger('submit')

    expect(gridStore.updateGrid).toHaveBeenCalledWith(7, expect.objectContaining({ cellOrder: 'FIXED' }))
  })

  it.each([
    ['RANDOM', true, 'gridEditor.orderAndSizeLocked'],
    ['FIXED', false, 'gridEditor.orderLocked'],
  ])('is locked when a game of a %s grid is started', async (cellOrder, sizeLocked, message) => {
    const cells = [1, 2, 3].map((n) => ({ id: n, position: n, content: 'c' + n, isChecked: n === 2 }))
    const { wrapper } = mountEditor(existingGrid({ cells, cellOrder }))
    await flushPromises()

    expect(wrapper.find('#grid-cell-order').element.disabled).toBe(true)
    expect(wrapper.find('#grid-size').element.disabled).toBe(sizeLocked)
    expect(wrapper.find('#cell-order-locked').text()).toBe(message)
  })

  it('is not locked before the first checked cell', async () => {
    const cells = [{ id: 1, position: 1, content: 'a', isChecked: false }]
    const { wrapper } = mountEditor(existingGrid({ cells, cellOrder: 'RANDOM' }))
    await flushPromises()

    expect(wrapper.find('#grid-cell-order').element.disabled).toBe(false)
    expect(wrapper.find('#grid-size').element.disabled).toBe(false)
    expect(wrapper.find('#cell-order-locked').exists()).toBe(false)
  })

  it('uses the fixed order for a grid without the setting', async () => {
    const { wrapper } = mountEditor(existingGrid())
    await flushPromises()

    expect(wrapper.find('#grid-cell-order').element.value).toBe('FIXED')
  })

  it('is hidden for a player who is not the creator', async () => {
    const { wrapper } = mountEditor(existingGrid({ creatorUsername: 'bob', cellOrder: 'RANDOM' }))
    await flushPromises()

    expect(wrapper.find('#grid-cell-order').exists()).toBe(false)
    expect(wrapper.find('#grid-join-mode').exists()).toBe(false)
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
