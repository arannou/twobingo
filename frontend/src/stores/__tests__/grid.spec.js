import { describe, it, expect, beforeEach, vi } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'
import { useGridStore, isGridComplete, isGridFull } from '../grid'
import { useUserStore } from '../user'
import { twobingoApi } from '../../services/api'

vi.mock('../../services/api', () => ({
  twobingoApi: {
    getGridsForUser: vi.fn(),
    getGridById: vi.fn(),
    createGrid: vi.fn(),
    updateGrid: vi.fn(),
    deleteGrid: vi.fn(),
    updateCell: vi.fn(),
    setGridArchived: vi.fn(),
    setGridJoinMode: vi.fn(),
    joinGrid: vi.fn(),
    getParticipations: vi.fn(),
    approveParticipation: vi.fn(),
    rejectParticipation: vi.fn(),
    kickParticipation: vi.fn(),
    banParticipation: vi.fn(),
  },
}))

const makeGrid = (id = 1) => ({
  id,
  name: 'Grid ' + id,
  cells: [
    { id: 10, position: 1, content: 'a', isChecked: false },
    { id: 11, position: 2, content: 'b', isChecked: true },
  ],
})

// resolves a pending promise from the outside
const deferred = () => {
  let resolve
  let reject
  const promise = new Promise((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

const cell = (store, cellId) => store.selectedGrid.cells.find((c) => c.id === cellId)

describe('grid store', () => {
  let store

  beforeEach(() => {
    vi.resetAllMocks()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    setActivePinia(createPinia())
    store = useGridStore()
  })

  it('does not filter on the owner by default (TBBUG-017)', () => {
    expect(store.filterOwner).toBe(false)
  })

  describe('fetchForUser', () => {
    it('loads the grids of the current filter', async () => {
      twobingoApi.getGridsForUser.mockResolvedValue({ grids: [makeGrid(1), makeGrid(2)] })

      await store.fetchForUser()

      expect(twobingoApi.getGridsForUser).toHaveBeenCalledWith(false)
      expect(store.grids.map((g) => g.id)).toEqual([1, 2])
      expect(store.loading).toBe(false)
      expect(store.error).toBeNull()
    })

    it('keeps an empty list when the response has no grids', async () => {
      twobingoApi.getGridsForUser.mockResolvedValue({})

      await store.fetchForUser()

      expect(store.grids).toEqual([])
    })

    it('stores the error message when the request fails', async () => {
      twobingoApi.getGridsForUser.mockRejectedValue(new Error('boom'))

      await store.fetchForUser()

      expect(store.error).toBe('boom')
      expect(store.loading).toBe(false)
    })

    it('ignores the late answer of an older request (TBBUG-023)', async () => {
      const [older, latest] = [deferred(), deferred()]
      twobingoApi.getGridsForUser.mockReturnValueOnce(older.promise).mockReturnValueOnce(latest.promise)
      const first = store.fetchForUser()
      const second = store.fetchForUser()

      older.resolve({ grids: [makeGrid(1)] })
      await first
      expect(store.grids).toEqual([])
      expect(store.loading).toBe(true)

      latest.resolve({ grids: [makeGrid(2)] })
      await second
      expect(store.grids.map((g) => g.id)).toEqual([2])
      expect(store.loading).toBe(false)
    })

    it('ignores the late error of an older request (TBBUG-023)', async () => {
      const older = deferred()
      twobingoApi.getGridsForUser.mockReturnValueOnce(older.promise).mockResolvedValueOnce({ grids: [makeGrid(2)] })
      const first = store.fetchForUser()
      await store.fetchForUser()

      older.reject(new Error('boom'))
      await first

      expect(store.error).toBeNull()
      expect(store.grids.map((g) => g.id)).toEqual([2])
    })

    it('forgets the list and the running request at the logout (TBBUG-023)', async () => {
      const userStore = useUserStore()
      userStore.currentUser = { username: 'ann' }
      store.grids = [makeGrid(1)]
      const running = deferred()
      twobingoApi.getGridsForUser.mockReturnValueOnce(running.promise)
      const request = store.fetchForUser()

      userStore.currentUser = {}
      expect(store.grids).toEqual([])
      expect(store.loading).toBe(false)
      running.resolve({ grids: [makeGrid(1)] })
      await request

      expect(store.grids).toEqual([])
    })
  })

  describe('fetchGridById', () => {
    it('selects and returns the fetched grid', async () => {
      twobingoApi.getGridById.mockResolvedValue(makeGrid(3))

      const grid = await store.fetchGridById(3)

      expect(grid.id).toBe(3)
      expect(store.selectedGrid.id).toBe(3)
    })

    it('returns undefined and stores the error when the grid is not found', async () => {
      twobingoApi.getGridById.mockRejectedValue(new Error('Failed to fetch grid'))

      const grid = await store.fetchGridById(99)

      expect(grid).toBeUndefined()
      expect(store.error).toBe('Failed to fetch grid')
    })
  })

  describe('createGrid', () => {
    it('sends the color name and adds the new grid to the list', async () => {
      twobingoApi.createGrid.mockResolvedValue({ id: 5, name: 'New' })

      const created = await store.createGrid({ name: 'New', gridColor: { name: 'Blue' } })

      expect(twobingoApi.createGrid).toHaveBeenCalledWith({ name: 'New', color: 'Blue' })
      expect(created.id).toBe(5)
      expect(store.grids).toContainEqual({ id: 5, name: 'New' })
    })

    it('throws and stores the error when the creation fails', async () => {
      twobingoApi.createGrid.mockRejectedValue(new Error('invalid'))

      await expect(store.createGrid({ name: '', gridColor: { name: 'Blue' } })).rejects.toThrow('invalid')
      expect(store.error).toBe('invalid')
    })
  })

  describe('updateGrid', () => {
    it('replaces the grid in the list and the selected grid', async () => {
      store.grids = [makeGrid(1)]
      store.selectedGrid = makeGrid(1)
      twobingoApi.updateGrid.mockResolvedValue({ id: 1, name: 'Renamed' })

      await store.updateGrid(1, { name: 'Renamed', gridColor: { name: 'Red' } })

      expect(twobingoApi.updateGrid).toHaveBeenCalledWith(1, { name: 'Renamed', color: 'Red' })
      expect(store.grids[0].name).toBe('Renamed')
      expect(store.selectedGrid.name).toBe('Renamed')
    })
  })

  describe('deleteGrid', () => {
    it('removes the grid from the list and clears the selection', async () => {
      store.grids = [makeGrid(1), makeGrid(2)]
      store.selectedGrid = makeGrid(1)
      twobingoApi.deleteGrid.mockResolvedValue(true)

      await store.deleteGrid(1)

      expect(store.grids.map((g) => g.id)).toEqual([2])
      expect(store.selectedGrid).toBeNull()
    })
  })

  describe('removeDeletedGrid (grid:deleted)', () => {
    it('forgets the deleted grid without calling the API', () => {
      store.grids = [makeGrid(1), makeGrid(2)]
      store.selectedGrid = makeGrid(1)

      store.removeDeletedGrid('1')

      expect(store.grids.map((g) => g.id)).toEqual([2])
      expect(store.selectedGrid).toBeNull()
      expect(twobingoApi.deleteGrid).not.toHaveBeenCalled()
    })
  })

  describe('leaveKickedGrid (grid:kicked)', () => {
    it('forgets the selected grid but keeps it in the dashboard list', () => {
      store.grids = [makeGrid(1), makeGrid(2)]
      store.selectedGrid = makeGrid(1)

      store.leaveKickedGrid('1')

      expect(store.selectedGrid).toBeNull()
      expect(store.grids.map((g) => g.id)).toEqual([1, 2])
    })

    it('keeps the selected grid when another grid is concerned', () => {
      store.selectedGrid = makeGrid(1)

      store.leaveKickedGrid(2)

      expect(store.selectedGrid.id).toBe(1)
    })
  })

  describe('setArchived', () => {
    it('removes an archived grid from the active grids view', async () => {
      store.grids = [makeGrid(1), makeGrid(2)]
      twobingoApi.setGridArchived.mockResolvedValue({ id: 1, isArchived: true })

      await store.setArchived(1, true)

      expect(store.grids.map((g) => g.id)).toEqual([2])
    })
  })

  describe('participations', () => {
    it('normalizes missing lists to empty arrays', async () => {
      twobingoApi.getParticipations.mockResolvedValue({ approved: [{ id: 1, pseudo: 'Ann' }] })

      await store.fetchParticipations(1)

      expect(store.participations).toEqual({ approved: [{ id: 1, pseudo: 'Ann' }], pending: [] })
    })

    it('empties the lists and throws when the request fails', async () => {
      store.participations = { approved: [{ id: 1 }], pending: [] }
      twobingoApi.getParticipations.mockRejectedValue(new Error('Forbidden'))

      await expect(store.fetchParticipations(1)).rejects.toThrow('Forbidden')
      expect(store.participations).toEqual({ approved: [], pending: [] })
    })

    it('refreshes the list after approving a participant', async () => {
      twobingoApi.approveParticipation.mockResolvedValue(true)
      twobingoApi.getParticipations.mockResolvedValue({ approved: [{ id: 7 }], pending: [] })

      await store.approveParticipation(1, 7)

      expect(twobingoApi.approveParticipation).toHaveBeenCalledWith(1, 7)
      expect(store.participations.approved).toEqual([{ id: 7 }])
    })

    it('refreshes the list after kicking a participant (TB-22)', async () => {
      twobingoApi.kickParticipation.mockResolvedValue({ id: 7, status: 'KICKED' })
      twobingoApi.getParticipations.mockResolvedValue({ approved: [{ id: 1 }], pending: [] })

      await store.kickParticipation(1, 7)

      expect(twobingoApi.kickParticipation).toHaveBeenCalledWith(1, 7)
      expect(store.participations.approved).toEqual([{ id: 1 }])
    })

    it('throws when the kick fails', async () => {
      twobingoApi.kickParticipation.mockRejectedValue(new Error('Only the creator of the grid can do this.'))

      await expect(store.kickParticipation(1, 7)).rejects.toThrow('Only the creator')
      expect(twobingoApi.getParticipations).not.toHaveBeenCalled()
    })

    it('refreshes the list after banning a participant (TB-22)', async () => {
      twobingoApi.banParticipation.mockResolvedValue({ id: 7, status: 'BANNED' })
      twobingoApi.getParticipations.mockResolvedValue({ approved: [{ id: 1 }], pending: [] })

      await store.banParticipation(1, 7)

      expect(twobingoApi.banParticipation).toHaveBeenCalledWith(1, 7)
      expect(store.participations.approved).toEqual([{ id: 1 }])
    })

    it('throws when the ban fails', async () => {
      twobingoApi.banParticipation.mockRejectedValue(new Error('This player is already banned.'))

      await expect(store.banParticipation(1, 7)).rejects.toThrow('already banned')
      expect(twobingoApi.getParticipations).not.toHaveBeenCalled()
    })
  })

  describe('toggleCell', () => {
    beforeEach(() => {
      store.selectedGrid = makeGrid(1)
    })

    it('checks the cell immediately and sends the change', async () => {
      const request = deferred()
      twobingoApi.updateCell.mockReturnValue(request.promise)

      const done = store.toggleCell(10, true)

      expect(cell(store, 10).isChecked).toBe(true)
      expect(twobingoApi.updateCell).toHaveBeenCalledWith(10, { checked: true })
      request.resolve({})
      await expect(done).resolves.toBe(true)
      expect(cell(store, 10).isChecked).toBe(true)
    })

    it('reverts the cell when the request fails', async () => {
      twobingoApi.updateCell.mockRejectedValue(new Error('offline'))

      const result = await store.toggleCell(10, true)

      expect(result).toBe(false)
      expect(cell(store, 10).isChecked).toBe(false)
      expect(store.error).toBe('offline')
    })
  })

  describe('applyCellChange (cell:changed)', () => {
    beforeEach(() => {
      store.selectedGrid = makeGrid(1)
    })

    it('updates the cell of the selected grid', () => {
      const applied = store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })

      expect(applied).toBe(true)
      expect(cell(store, 10).isChecked).toBe(true)
    })

    it('replaces the cell object so that cell components see the change', () => {
      const before = cell(store, 11)

      store.applyCellChange({ gridId: 1, cellId: 11, isChecked: false })

      expect(cell(store, 11)).not.toBe(before)
      expect(cell(store, 11).isChecked).toBe(false)
    })

    it('accepts ids sent as strings', () => {
      store.applyCellChange({ gridId: '1', cellId: '10', isChecked: true })

      expect(cell(store, 10).isChecked).toBe(true)
    })

    it('ignores events for another grid', () => {
      const applied = store.applyCellChange({ gridId: 2, cellId: 10, isChecked: true })

      expect(applied).toBe(false)
      expect(cell(store, 10).isChecked).toBe(false)
    })

    it('ignores events when no grid is selected', () => {
      store.selectedGrid = null

      expect(store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })).toBe(false)
    })

    it('ignores unknown cells and malformed events', () => {
      expect(store.applyCellChange({ gridId: 1, cellId: 999, isChecked: true })).toBe(false)
      expect(store.applyCellChange(undefined)).toBe(false)
    })

    it('does not re-apply the echo of a local toggle still in flight', async () => {
      const first = deferred()
      const second = deferred()
      twobingoApi.updateCell.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)

      // the user checks then un-checks quickly; the echo of the first toggle arrives late
      const checkDone = store.toggleCell(10, true)
      const uncheckDone = store.toggleCell(10, false)
      first.resolve({})
      await checkDone
      const applied = store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })

      expect(applied).toBe(false)
      expect(cell(store, 10).isChecked).toBe(false)

      second.resolve({})
      await uncheckDone
      // once nothing is in flight, remote changes are applied again
      expect(store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })).toBe(true)
    })

    // TBBUG-012
    it('applies a change of another player received during a local toggle', async () => {
      const request = deferred()
      twobingoApi.updateCell.mockReturnValue(request.promise)

      // A checks the cell; the server handles A, then B un-checks it; both events arrive before A's answer
      const done = store.toggleCell(10, true)
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: false })
      expect(cell(store, 10).isChecked).toBe(true)

      request.resolve({})
      await done

      expect(cell(store, 10).isChecked).toBe(false)
    })

    it('keeps the local toggle when the server handled it after the other player', async () => {
      const request = deferred()
      twobingoApi.updateCell.mockReturnValue(request.promise)

      // B un-checks first, then the server handles A's check
      const done = store.toggleCell(10, true)
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: false })
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })
      request.resolve({})
      await done

      expect(cell(store, 10).isChecked).toBe(true)
    })

    it('ends with the server state when our echo arrives after the answer', async () => {
      const request = deferred()
      twobingoApi.updateCell.mockReturnValue(request.promise)

      // B un-checks first; A's echo arrives after A's answer
      const done = store.toggleCell(10, true)
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: false })
      request.resolve({})
      await done
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })

      expect(cell(store, 10).isChecked).toBe(true)
    })

    it('applies a change of another player after a failed toggle', async () => {
      const request = deferred()
      twobingoApi.updateCell.mockReturnValue(request.promise)
      store.selectedGrid.cells[0].isChecked = true

      // A un-checks, the request fails; meanwhile B un-checked the cell
      const done = store.toggleCell(10, false)
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: false })
      request.reject(new Error('offline'))
      await done

      expect(cell(store, 10).isChecked).toBe(false)
    })

    it('does not apply a kept event when another grid is now selected', async () => {
      const request = deferred()
      twobingoApi.updateCell.mockReturnValue(request.promise)

      const done = store.toggleCell(10, true)
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: true })
      store.applyCellChange({ gridId: 1, cellId: 10, isChecked: false })
      const other = makeGrid(2)
      store.selectedGrid = other
      request.resolve({})
      await done

      expect(cell(store, 10).isChecked).toBe(false)
      expect(store.selectedGrid.id).toBe(2)
    })
  })

  describe('refreshGrid (grid:updated / reconnection)', () => {
    it('reloads the selected grid over REST', async () => {
      store.selectedGrid = makeGrid(1)
      const fresh = makeGrid(1)
      fresh.cells[0].isChecked = true
      twobingoApi.getGridById.mockResolvedValue(fresh)

      await store.refreshGrid(1)

      expect(twobingoApi.getGridById).toHaveBeenCalledWith(1)
      expect(cell(store, 10).isChecked).toBe(true)
      expect(store.loading).toBe(false)
    })

    it('does nothing for another grid', async () => {
      store.selectedGrid = makeGrid(1)

      const result = await store.refreshGrid(2)

      expect(result).toBeNull()
      expect(twobingoApi.getGridById).not.toHaveBeenCalled()
    })

    it('keeps the current grid when the request fails', async () => {
      store.selectedGrid = makeGrid(1)
      twobingoApi.getGridById.mockRejectedValue(new Error('offline'))

      await store.refreshGrid(1)

      expect(store.selectedGrid.id).toBe(1)
      expect(store.error).toBe('offline')
    })
  })
})

describe('grid completion (TB-21)', () => {
  const grid = (size, checked, total = size * size) => ({
    id: 1,
    size,
    cells: Array.from({ length: total }, (_, i) => ({ id: i, position: i + 1, isChecked: i < checked })),
  })

  it('needs size x size checked cells', () => {
    expect(isGridComplete(grid(3, 8))).toBe(false)
    expect(isGridComplete(grid(3, 9))).toBe(true)
    expect(isGridComplete(grid(4, 16))).toBe(true)
    expect(isGridComplete(grid(5, 24))).toBe(false)
    expect(isGridComplete(grid(5, 25))).toBe(true)
  })

  it('is false when the grid has less cells than size x size', () => {
    expect(isGridComplete(grid(3, 8, 8))).toBe(false)
  })

  it('is false for a missing grid, size or cell list', () => {
    expect(isGridComplete(null)).toBe(false)
    expect(isGridComplete({ size: 3 })).toBe(false)
    expect(isGridComplete({ cells: [] })).toBe(false)
  })

  it('selectedGridComplete follows the cell changes of the selected grid', () => {
    setActivePinia(createPinia())
    const store = useGridStore()
    store.selectedGrid = { ...grid(2, 3), id: 1 }
    expect(store.selectedGridComplete).toBe(false)

    store.applyCellChange({ gridId: 1, cellId: 3, isChecked: true })
    expect(store.selectedGridComplete).toBe(true)

    store.applyCellChange({ gridId: 1, cellId: 0, isChecked: false })
    expect(store.selectedGridComplete).toBe(false)
  })
})

describe('grid with empty cells (decision 2026-12-19 #2)', () => {
  const grid = (size, contents) => ({ size, cells: contents.map((content, i) => ({ id: i, position: i + 1, content })) })

  it('is full only when size x size cells have a content', () => {
    expect(isGridFull(grid(2, ['a', 'b', 'c', 'd']))).toBe(true)
    expect(isGridFull(grid(2, ['a', 'b', 'c']))).toBe(false)
    expect(isGridFull(grid(2, ['a', 'b', 'c', '  ']))).toBe(false)
    expect(isGridFull(grid(2, ['a', 'b', 'c', null]))).toBe(false)
    expect(isGridFull(null)).toBe(false)
  })
})
