import { defineStore } from 'pinia';
import { ref, computed, watch } from 'vue';
import { twobingoApi } from '../services/api';
import { INVALID_TOKEN_CODE } from '../services/apiError';
import { useUserStore } from './user';

// TB-21: the players win together when all the cells are checked, that is size x size checked cells
// (9 for a 3x3 grid). Same rule as GridService.isGridComplete in the backend.
export const isGridComplete = (grid) => {
    const size = parseInt(grid?.size);
    if (!Array.isArray(grid?.cells) || !(size > 0)) return false;
    return grid.cells.filter((cell) => cell?.isChecked).length >= size * size;
};

// a grid can be played only when all its size x size cells have a content (decision 2026-12-19 #2).
// Same rule as GridService.isGridFull in the backend.
export const isGridFull = (grid) => {
    const size = parseInt(grid?.size);
    if (!Array.isArray(grid?.cells) || !(size > 0)) return false;
    return grid.cells.filter((cell) => cell?.content != null && String(cell.content).trim() !== '').length >= size * size;
};

export const useGridStore = defineStore('grid', () => {
    // State
    const grids = ref([]);
    const selectedGrid = ref(null);
    const loading = ref(false);
    const error = ref(null);
    // dashboard view: false = active grids, true = archived grids
    const filterArchived = ref(false);
    // dashboard view: true = only the grids created by the user (TBBUG-017)
    const filterOwner = ref(false);
    // participants of the selected grid: { approved: [], pending: [] }
    const participations = ref({ approved: [], pending: [] });
    // message shown once on the dashboard (e.g. the played grid was deleted)
    const infoMessage = ref(null);

    const updateCellContent = (cellIndex, content) => {

    };

    // const categories = computed(() => {
    //     const cats = new Set(items.value.map((item) => item.category).filter(Boolean));
    //     return Array.from(cats).sort();
    // });

    // const suppliers = computed(() => {
    //     const sups = new Set(items.value.map((item) => item.supplier).filter(Boolean));
    //     return Array.from(sups).sort();
    // });

    // number of the latest request of the dashboard list: older answers are ignored (TBBUG-023)
    let lastFetch = 0;

    // login, logout or end of the session: the list of the previous user must not stay
    const userStore = useUserStore();
    watch(() => userStore.currentUser.username, () => {
        lastFetch++;
        grids.value = [];
        loading.value = false;
        error.value = null;
    }, { flush: 'sync' });

    // Actions
    const fetchForUser = async () => {
        const current = ++lastFetch;
        loading.value = true;
        error.value = null;

        try {
            const gridsMap = await twobingoApi.getGridsForUser(filterArchived.value);
            if (current === lastFetch) grids.value = gridsMap.grids || [];
        } catch (err) {
            if (current === lastFetch) error.value = err.message;
            console.error('Error fetching grids:', err);
        } finally {
            if (current === lastFetch) loading.value = false;
        }
    };


    const fetchGridById = async (id) => {
        loading.value = true;
        error.value = null;
        try {
            selectedGrid.value = await twobingoApi.getGridById(id);
            return selectedGrid.value;
        } catch (err) {
            error.value = err.message;
            console.error('Error fetching grid:', err);
        } finally {
            loading.value = false;
        }
    };


    const createGrid = async (gridData) => {
        loading.value = true;
        error.value = null;
        try {
            const toCreate = { ...gridData, color: gridData.gridColor.name };
            delete toCreate.gridColor;
            const newGrid = await twobingoApi.createGrid(toCreate);
            grids.value.push(newGrid);
            return newGrid;
        } catch (err) {
            error.value = err.message;
            console.error('Error creating grid:', err);
            throw err;
        } finally {
            loading.value = false;
        }
    };

    const updateGrid = async (id, gridData) => {
        loading.value = true;
        error.value = null;
        try {
            const toUpdate = { ...gridData, color: gridData.gridColor.name };
            delete toUpdate.gridColor;
            const updatedGrid = await twobingoApi.updateGrid(id, toUpdate);
            const index = grids.value.findIndex((grid) => grid.id === id);
            if (index !== -1) {
                grids.value[index] = updatedGrid;
            }
            if (selectedGrid.value && selectedGrid.value.id === id) {
                selectedGrid.value = updatedGrid;
            }
            return updatedGrid;
        } catch (err) {
            error.value = err.message;
            console.error('Error updating grid:', err);
            throw err.message;
        } finally {
            loading.value = false;
        }
    };

    const deleteGrid = async (id) => {
        loading.value = true;
        error.value = null;
        try {
            await twobingoApi.deleteGrid(id);
            grids.value = grids.value.filter((grid) => grid.id !== id);
            if (selectedGrid.value && selectedGrid.value.id === id) {
                selectedGrid.value = null;
            }
            return true;
        } catch (err) {
            // a toast tells that the session is over: no error on the list of the guest (TBBUG-022)
            if (err.code !== INVALID_TOKEN_CODE) error.value = err.message;
            console.error('Error deleting grid:', err);
            throw err;
        } finally {
            loading.value = false;
        }
    };

    const updateCell = async (cellId, { checked: isChecked }) => {
        loading.value = true;
        error.value = null;
        try {
            const updatedCell = await twobingoApi.updateCell(cellId, { checked: isChecked });
            return updatedCell;
        } catch (err) {
            error.value = err.message;
            console.error('Error updating cell:', err);
            throw err;
        } finally {
            loading.value = false;
        }
    };

    // ---- real-time grid sync (TB-09) ----

    // cells with a local toggle request in flight, by cell id:
    // { pending, succeeded, ignored, lastIgnored } (see toggleCell and applyCellChange)
    const pendingCellToggles = new Map();

    const isSelectedGrid = (gridId) =>
        gridId != null && selectedGrid.value != null && String(selectedGrid.value.id) === String(gridId);

    // replace the cell object (not mutate it) so that cell components see the new value
    const setCellChecked = (cellId, isChecked) => {
        const cells = selectedGrid.value?.cells;
        if (!cells) return false;
        const index = cells.findIndex((cell) => String(cell.id) === String(cellId));
        if (index === -1) return false;
        if (Boolean(cells[index].isChecked) === Boolean(isChecked)) return false;
        cells[index] = { ...cells[index], isChecked: Boolean(isChecked) };
        return true;
    };

    // check / un-check a cell of the selected grid: optimistic update, reverted if the request fails.
    // While requests for a cell are in flight, 'cell:changed' events of this cell are not applied but counted
    // (see applyCellChange). The server sends one event per successful request (our "echo"), in the order it
    // handles them. When the last request ends:
    // - if we got at least as many events as successful requests, all our echoes are in, so the last event is
    //   the server state: apply it (TBBUG-012, a change of another player is not lost);
    // - else some of our echoes are still to come, and they will be applied normally, in the server order.
    const toggleCell = async (cellId, isChecked) => {
        const previous = selectedGrid.value?.cells?.find((cell) => String(cell.id) === String(cellId))?.isChecked;
        setCellChecked(cellId, isChecked);
        const key = String(cellId);
        let toggle = pendingCellToggles.get(key);
        if (!toggle) {
            toggle = { pending: 0, succeeded: 0, ignored: 0, lastIgnored: null };
            pendingCellToggles.set(key, toggle);
        }
        toggle.pending += 1;
        error.value = null;
        try {
            await twobingoApi.updateCell(cellId, { checked: isChecked });
            toggle.succeeded += 1;
            return true;
        } catch (err) {
            error.value = err.message;
            console.error('Error updating cell:', err);
            setCellChecked(cellId, previous);
            return false;
        } finally {
            toggle.pending -= 1;
            if (toggle.pending === 0) {
                pendingCellToggles.delete(key);
                if (toggle.ignored > 0 && toggle.ignored >= toggle.succeeded) {
                    applyCellChange(toggle.lastIgnored);
                }
            }
        }
    };

    // 'cell:changed' event. Ignored for other grids. While a local toggle of the same cell is in flight, the event
    // is kept for later (it may be the server echo of our own optimistic toggle, see toggleCell).
    const applyCellChange = (event) => {
        if (!event || !isSelectedGrid(event.gridId)) return false;
        const toggle = pendingCellToggles.get(String(event.cellId));
        if (toggle) {
            toggle.ignored += 1;
            toggle.lastIgnored = event;
            return false;
        }
        return setCellChecked(event.cellId, event.isChecked);
    };

    // 'grid:updated' event and reconnection: reload the selected grid without the loading state
    const refreshGrid = async (gridId) => {
        if (!isSelectedGrid(gridId)) return null;
        try {
            const grid = await twobingoApi.getGridById(gridId);
            if (isSelectedGrid(gridId)) {
                selectedGrid.value = grid;
            }
            return grid;
        } catch (err) {
            error.value = err.message;
            console.error('Error refreshing grid:', err);
            return null;
        }
    };

    const selectedGridComplete = computed(() => isGridComplete(selectedGrid.value));

    // 'grid:deleted' event: forget the grid everywhere
    const removeDeletedGrid = (gridId) => {
        grids.value = grids.value.filter((grid) => String(grid.id) !== String(gridId));
        if (isSelectedGrid(gridId)) {
            selectedGrid.value = null;
        }
    };

    // 'grid:kicked' or 'grid:banned' event: the player was removed from the grid (TB-22) and cannot see it any more
    const leaveKickedGrid = (gridId) => {
        if (isSelectedGrid(gridId)) {
            selectedGrid.value = null;
        }
    };

    const toggleArchivedFilter = () => fetchForUser();

    const replaceGrid = (updatedGrid) => {
        const index = grids.value.findIndex((grid) => grid.id === updatedGrid.id);
        if (index !== -1) {
            grids.value[index] = updatedGrid;
        }
        if (selectedGrid.value && selectedGrid.value.id === updatedGrid.id) {
            selectedGrid.value = { ...selectedGrid.value, ...updatedGrid };
        }
    };

    // creator-only: archive / unarchive a grid. The grid leaves the current dashboard view immediately.
    const setArchived = async (id, archived) => {
        error.value = null;
        try {
            const updatedGrid = await twobingoApi.setGridArchived(id, archived);
            if (Boolean(updatedGrid.isArchived) !== filterArchived.value) {
                grids.value = grids.value.filter((grid) => grid.id !== id);
            } else {
                replaceGrid(updatedGrid);
            }
            if (selectedGrid.value && selectedGrid.value.id === id) {
                selectedGrid.value = { ...selectedGrid.value, ...updatedGrid };
            }
            return updatedGrid;
        } catch (err) {
            if (err.code !== INVALID_TOKEN_CODE) error.value = err.message;
            console.error('Error archiving grid:', err);
            throw err;
        }
    };

    // creator-only: change the join mode (OPEN | APPROVAL)
    const setJoinMode = async (id, joinMode) => {
        error.value = null;
        try {
            const updatedGrid = await twobingoApi.setGridJoinMode(id, joinMode);
            replaceGrid(updatedGrid);
            return updatedGrid;
        } catch (err) {
            error.value = err.message;
            console.error('Error updating join mode:', err);
            throw err;
        }
    };

    const joinGrid = async (shareURL, pseudo) => {
        error.value = null;
        try {
            return await twobingoApi.joinGrid(shareURL, pseudo);
        } catch (err) {
            error.value = err.message;
            console.error('Error joining grid:', err);
            throw err;
        }
    };

    const fetchParticipations = async (gridId) => {
        try {
            const result = await twobingoApi.getParticipations(gridId);
            participations.value = {
                approved: result.approved || [],
                pending: result.pending || [],
            };
            return participations.value;
        } catch (err) {
            participations.value = { approved: [], pending: [] };
            console.error('Error fetching participants:', err);
            throw err;
        }
    };

    // creator-only moderation; the list is refreshed after each action
    const approveParticipation = async (gridId, participationId) => {
        await twobingoApi.approveParticipation(gridId, participationId);
        return fetchParticipations(gridId);
    };

    const rejectParticipation = async (gridId, participationId) => {
        await twobingoApi.rejectParticipation(gridId, participationId);
        return fetchParticipations(gridId);
    };

    // creator-only (TB-22): the kicked player loses access to the grid at once
    const kickParticipation = async (gridId, participationId) => {
        await twobingoApi.kickParticipation(gridId, participationId);
        return fetchParticipations(gridId);
    };

    // creator-only (TB-22): the banned player loses access to the grid and can never join it again
    const banParticipation = async (gridId, participationId) => {
        await twobingoApi.banParticipation(gridId, participationId);
        return fetchParticipations(gridId);
    };

    return {
        // State
        grids,
        selectedGrid,
        loading,
        error,
        filterArchived,
        filterOwner,
        participations,
        infoMessage,

        // Computed
        selectedGridComplete,

        // Actions
        updateCellContent,

        fetchForUser,
        fetchGridById,

        createGrid,
        updateGrid,
        deleteGrid,
        updateCell,
        toggleCell,
        applyCellChange,
        refreshGrid,
        removeDeletedGrid,
        leaveKickedGrid,

        toggleArchivedFilter,
        setArchived,
        setJoinMode,
        joinGrid,
        fetchParticipations,
        approveParticipation,
        rejectParticipation,
        kickParticipation,
        banParticipation,
    };
});
