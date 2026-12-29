import { describe, it, expect, beforeEach, vi } from 'vitest'
import { reactive, nextTick } from 'vue'
import { mount, flushPromises } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import GridPlayer from '../GridPlayer.vue'
import { useGridStore } from '../../../stores/grid'
import { useNotificationStore } from '../../../stores/notifications'

const route = reactive({ params: { gridId: '1' } })
const router = { push: vi.fn() }

vi.mock('vue-router', () => ({ useRoute: () => route, useRouter: () => router }))
vi.mock('vue-i18n', () => ({ useI18n: () => ({ t: (key) => key }) }))

// listener registered on the notifications store for an event
const listener = (notificationStore, event) =>
  notificationStore.onEvent.mock.calls.find(([name]) => name === event)[1]

const mountPlayer = (fetchedGrid = { id: 1, cells: [] }) => {
  const pinia = createTestingPinia({ createSpy: vi.fn })
  const gridStore = useGridStore(pinia)
  const notificationStore = useNotificationStore(pinia)
  gridStore.fetchGridById.mockResolvedValue(fetchedGrid)
  const wrapper = mount(GridPlayer, {
    global: {
      plugins: [pinia],
      stubs: { CellComponent: true, GridParticipants: true },
    },
  })
  return { wrapper, gridStore, notificationStore }
}

describe('GridPlayer real-time sync', () => {
  beforeEach(() => {
    route.params = { gridId: '1' }
    router.push.mockClear()
  })

  it('joins the grid room and listens to grid events on mount', () => {
    const { notificationStore } = mountPlayer()

    expect(notificationStore.joinGridRoom).toHaveBeenCalledWith(1)
    const events = notificationStore.onEvent.mock.calls.map(([name]) => name)
    expect(events).toEqual(
      expect.arrayContaining(['cell:changed', 'grid:updated', 'grid:deleted', 'grid:kicked', 'grid:banned',
        'grid:completed', 'connect']))
  })

  it('applies cell:changed events through the grid store', () => {
    const { gridStore, notificationStore } = mountPlayer()
    const event = { gridId: 1, cellId: 10, isChecked: true }

    listener(notificationStore, 'cell:changed')(event)

    expect(gridStore.applyCellChange).toHaveBeenCalledWith(event)
  })

  it('refetches the grid on grid:updated for this grid only', () => {
    const { gridStore, notificationStore } = mountPlayer()
    const onGridUpdated = listener(notificationStore, 'grid:updated')

    onGridUpdated({ gridId: 2 })
    expect(gridStore.refreshGrid).not.toHaveBeenCalled()

    onGridUpdated({ gridId: 1 })
    expect(gridStore.refreshGrid).toHaveBeenCalledWith(1)
  })

  it('goes back to the dashboard with a message when this grid is deleted', () => {
    const { gridStore, notificationStore } = mountPlayer()
    const onGridDeleted = listener(notificationStore, 'grid:deleted')

    onGridDeleted({ gridId: 2 })
    expect(router.push).not.toHaveBeenCalled()

    onGridDeleted({ gridId: 1 })
    expect(gridStore.removeDeletedGrid).toHaveBeenCalledWith(1)
    expect(gridStore.infoMessage).toBe('gridPlayer.gridDeleted')
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('goes back to the dashboard with a message when the player is kicked (TB-22)', () => {
    const { gridStore, notificationStore } = mountPlayer()
    const onGridKicked = listener(notificationStore, 'grid:kicked')

    onGridKicked({ gridId: 2 })
    expect(router.push).not.toHaveBeenCalled()
    expect(gridStore.leaveKickedGrid).not.toHaveBeenCalled()

    onGridKicked({ gridId: 1 })
    expect(gridStore.leaveKickedGrid).toHaveBeenCalledWith(1)
    expect(gridStore.infoMessage).toBe('gridPlayer.kicked')
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('goes back to the dashboard with a specific message when the player is banned (TB-22)', () => {
    const { gridStore, notificationStore } = mountPlayer()
    const onGridBanned = listener(notificationStore, 'grid:banned')

    onGridBanned({ gridId: 2 })
    expect(router.push).not.toHaveBeenCalled()
    expect(gridStore.leaveKickedGrid).not.toHaveBeenCalled()

    onGridBanned({ gridId: 1 })
    expect(gridStore.leaveKickedGrid).toHaveBeenCalledWith(1)
    expect(gridStore.infoMessage).toBe('gridPlayer.banned')
    expect(router.push).toHaveBeenCalledWith('/')
  })

  it('refetches the grid on grid:completed for this grid only (TB-21)', () => {
    const { gridStore, notificationStore } = mountPlayer()
    const onGridCompleted = listener(notificationStore, 'grid:completed')

    onGridCompleted({ gridId: 2 })
    expect(gridStore.refreshGrid).not.toHaveBeenCalled()

    onGridCompleted({ gridId: 1 })
    expect(gridStore.refreshGrid).toHaveBeenCalledWith(1)
  })

  it('shows the win banner only when all the cells are checked (TB-21)', async () => {
    const cells = (checked) => [1, 2, 3, 4].map((n) => ({ id: n, position: n, content: 'c' + n, isChecked: n <= checked }))
    const { wrapper, gridStore } = mountPlayer()

    gridStore.selectedGrid = { id: 1, size: 2, color: 'x', cells: cells(3) }
    await nextTick()
    expect(wrapper.find('.completed-message').exists()).toBe(false)
    expect(wrapper.find('.confetti').exists()).toBe(false)
    expect(wrapper.find('[role="status"]').exists()).toBe(true)

    gridStore.selectedGrid = { id: 1, size: 2, color: 'x', cells: cells(4) }
    await nextTick()
    expect(wrapper.find('.completed-message').text()).toBe('gridPlayer.completed')
    // only decoration: not read by a screen reader
    expect(wrapper.find('.confetti').attributes('aria-hidden')).toBe('true')
  })

  it('makes a grid with empty cells read-only, with a message (decision 2026-12-19 #2)', async () => {
    const { wrapper, gridStore } = mountPlayer()
    const cells = [1, 2, 3].map((n) => ({ id: n, position: n, content: 'c' + n, isChecked: false }))

    gridStore.selectedGrid = { id: 1, size: 2, color: 'x', cells }
    await nextTick()
    expect(wrapper.text()).toContain('gridPlayer.emptyCells')
    expect(wrapper.findAllComponents({ name: 'CellComponent' }).every((cell) => cell.props('readonly'))).toBe(true)

    gridStore.selectedGrid = { id: 1, size: 2, color: 'x', cells: [...cells, { id: 4, position: 4, content: 'c4' }] }
    await nextTick()
    expect(wrapper.text()).not.toContain('gridPlayer.emptyCells')
    expect(wrapper.findAllComponents({ name: 'CellComponent' }).some((cell) => cell.props('readonly'))).toBe(false)
  })

  it('joins again and resyncs the grid on reconnection', () => {
    const { gridStore, notificationStore } = mountPlayer()
    notificationStore.joinGridRoom.mockClear()

    listener(notificationStore, 'connect')()

    expect(notificationStore.joinGridRoom).toHaveBeenCalledWith(1)
    expect(gridStore.refreshGrid).toHaveBeenCalledWith(1)
  })

  it('moves to the new room when the route grid changes', async () => {
    const { gridStore, notificationStore } = mountPlayer()

    route.params = { gridId: '2' }
    await nextTick()

    expect(notificationStore.leaveGridRoom).toHaveBeenCalledWith(1)
    expect(notificationStore.joinGridRoom).toHaveBeenLastCalledWith(2)
    expect(gridStore.fetchGridById).toHaveBeenLastCalledWith(2)
  })

  it('leaves the room and removes every listener on unmount', async () => {
    const { wrapper, notificationStore } = mountPlayer()
    await flushPromises()
    const added = notificationStore.onEvent.mock.calls

    wrapper.unmount()

    expect(notificationStore.leaveGridRoom).toHaveBeenCalledWith(1)
    expect(notificationStore.offEvent.mock.calls).toEqual(added)
  })

  it('shows a message instead of the grid when it cannot be opened (TBBUG-008)', async () => {
    // the store returns no grid when the backend refuses the grid (403 for a pending player)
    const { wrapper } = mountPlayer(null)
    await flushPromises()

    expect(wrapper.find('.not-allowed').text()).toBe('gridPlayer.notAllowed')
    expect(wrapper.find('.grid-container').exists()).toBe(false)
  })
})

describe('GridPlayer cell order (TB-20)', () => {
  const randomGrid = (overrides = {}) => ({
    id: 1, size: 2, color: 'x', cellOrder: 'RANDOM', displayOrder: [3, 1, 4, 2],
    cells: [1, 2, 3, 4].map((n) => ({ id: n * 10, position: n, content: 'c' + n, isChecked: false })),
    ...overrides,
  })

  // real cells, and the real store actions named in `realActions`
  const mountGrid = async (selectedGrid, { fetchedGrid = null, realActions = [] } = {}) => {
    const pinia = createTestingPinia({
      createSpy: vi.fn,
      initialState: { grid: { selectedGrid } },
      stubActions: (name) => !realActions.includes(name),
    })
    const gridStore = useGridStore(pinia)
    gridStore.fetchGridById.mockImplementation(async () => {
      gridStore.selectedGrid = fetchedGrid
      return fetchedGrid
    })
    const wrapper = mount(GridPlayer, { global: { plugins: [pinia], stubs: { GridParticipants: true } } })
    await flushPromises()
    return { wrapper, gridStore }
  }

  const texts = (wrapper) => wrapper.findAll('.grid-cell').map((cell) => cell.text())

  beforeEach(() => {
    route.params = { gridId: '1' }
  })

  it('shows the cells in the order of the player', async () => {
    const { wrapper, gridStore } = await mountGrid(randomGrid())

    expect(texts(wrapper)).toEqual(['c3', 'c1', 'c4', 'c2'])
    expect(gridStore.fetchGridById).not.toHaveBeenCalled()
  })

  it('checks the cell shown in the place, by id', async () => {
    const { wrapper, gridStore } = await mountGrid(randomGrid())

    await wrapper.findAll('.check-input')[0].setValue(true)

    expect(gridStore.toggleCell).toHaveBeenCalledTimes(1)
    expect(gridStore.toggleCell).toHaveBeenCalledWith(30, true)
  })

  it('keeps the order and checks the right place after a cell change', async () => {
    const { wrapper, gridStore } = await mountGrid(randomGrid(), { realActions: ['applyCellChange'] })

    gridStore.applyCellChange({ gridId: 1, cellId: 40, isChecked: true })
    await nextTick()

    expect(texts(wrapper)).toEqual(['c3', 'c1', 'c4', 'c2'])
    expect(wrapper.findAll('.check-input').map((input) => input.element.checked)).toEqual([false, false, true, false])
  })

  it('names an empty cell after the place the player sees', async () => {
    const grid = randomGrid()
    grid.cells = grid.cells.filter((cell) => cell.position !== 3)
    const { wrapper } = await mountGrid(grid)

    expect(texts(wrapper)).toEqual(['1', 'c1', 'c4', 'c2'])
  })

  it('shows the fixed order for a fixed grid', async () => {
    const { wrapper, gridStore } = await mountGrid(randomGrid({ cellOrder: 'FIXED', displayOrder: null }))

    expect(texts(wrapper)).toEqual(['c1', 'c2', 'c3', 'c4'])
    expect(gridStore.fetchGridById).not.toHaveBeenCalled()
  })

  it.each([
    ['missing', undefined],
    ['too short', [3, 1]],
    ['with a repeated position', [3, 3, 4, 2]],
    ['with an unknown position', [3, 1, 9, 2]],
  ])('falls back to the fixed order when the display order is %s', async (_, displayOrder) => {
    const grid = randomGrid({ displayOrder })
    const { wrapper } = await mountGrid(grid, { fetchedGrid: grid })

    expect(texts(wrapper)).toEqual(['c1', 'c2', 'c3', 'c4'])
  })

  it('fetches a selected random grid again when it has no display order', async () => {
    const { wrapper, gridStore } = await mountGrid(randomGrid({ displayOrder: undefined }), { fetchedGrid: randomGrid() })

    expect(gridStore.fetchGridById).toHaveBeenCalledTimes(1)
    expect(gridStore.fetchGridById).toHaveBeenCalledWith(1)
    expect(texts(wrapper)).toEqual(['c3', 'c1', 'c4', 'c2'])
  })
})
