import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { twobingoApi } from '../services/api';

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
    // last failed reload of the selected grid: { gridId, error }. The play page leaves the grid if the access is lost
    const refreshError = ref(null);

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

    // Actions
    const fetchForUser = async () => {
        loading.value = true;
        error.value = null;

        try {
            const gridsMap = await twobingoApi.getGridsForUser(filterArchived.value);
            grids.value = gridsMap.grids || [];
        } catch (err) {
            error.value = err.message;
            console.error('Error fetching grids:', err);
        } finally {
            loading.value = false;
        }
    };


    const fetchGridById = async (id) => {
        const load = startLoad(id);
        latestFetchNumber = load.number;
        if (!isSelectedGrid(id)) {
            selectedGrid.value = null;
        }
        // false when another grid was opened during the request (TBBUG-024)
        const isCurrent = () =>
            load.number === latestFetchNumber && (!selectedGrid.value || isSelectedGrid(id));
        loading.value = true;
        error.value = null;
        try {
            const grid = await twobingoApi.getGridById(id);
            return isCurrent() && applyLoad(load, grid) ? selectedGrid.value : grid;
        } catch (err) {
            if (isCurrent()) error.value = err.message;
            console.error('Error fetching grid:', err);
        } finally {
            loadsInFlight.delete(load);
            if (load.number === latestFetchNumber) loading.value = false;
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
            error.value = err.message;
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
    // { gridId, pending, succeeded, ignored, lastIgnored, shown, serverValue }
    // (see toggleCell, applyCellChange and applyLoad)
    const pendingCellToggles = new Map();

    // requests of a whole grid in flight: { gridId, number, changes }. The answer can be older than the changes
    // received during the request, so they are kept (cell id -> isChecked) and put on the answer (TBBUG-024).
    // If the answer is newer than a kept change, the event of the newer change is still to come.
    const loadsInFlight = new Set();
    let lastLoadNumber = 0;
    let appliedLoadNumber = 0;
    let latestFetchNumber = 0;

    const startLoad = (gridId) => {
        const load = { gridId, number: ++lastLoadNumber, changes: new Map() };
        loadsInFlight.add(load);
        return load;
    };

    const recordCellChange = (gridId, cellId, isChecked) => {
        loadsInFlight.forEach((load) => {
            if (String(load.gridId) === String(gridId)) load.changes.set(String(cellId), Boolean(isChecked));
        });
    };

    // select the loaded grid, except if a newer load is already applied
    const applyLoad = (load, grid) => {
        if (load.number < appliedLoadNumber) return false;
        appliedLoadNumber = load.number;
        const cells = grid?.cells?.map((cell) => {
            const key = String(cell.id);
            const serverValue = load.changes.get(key) ?? Boolean(cell.isChecked);
            const toggle = pendingCellToggles.get(key);
            if (toggle) toggle.serverValue = serverValue;
            return { ...cell, isChecked: toggle ? toggle.shown : serverValue };
        });
        selectedGrid.value = cells ? { ...grid, cells } : grid;
        return true;
    };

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
            toggle = { gridId: selectedGrid.value?.id, pending: 0, succeeded: 0, ignored: 0, lastIgnored: null };
            pendingCellToggles.set(key, toggle);
        }
        toggle.pending += 1;
        toggle.shown = Boolean(isChecked);
        error.value = null;
        try {
            await twobingoApi.updateCell(cellId, { checked: isChecked });
            toggle.succeeded += 1;
            toggle.serverValue = undefined;
            return true;
        } catch (err) {
            error.value = err.message;
            console.error('Error updating cell:', err);
            // a grid loaded during the request is newer than the previous value
            toggle.shown = Boolean(toggle.serverValue ?? previous);
            setCellChecked(cellId, toggle.shown);
            return false;
        } finally {
            toggle.pending -= 1;
            if (toggle.pending === 0) {
                pendingCellToggles.delete(key);
                if (toggle.ignored > 0 && toggle.ignored >= toggle.succeeded) {
                    applyCellChange(toggle.lastIgnored);
                } else if (toggle.succeeded > 0) {
                    recordCellChange(toggle.gridId, cellId, toggle.shown);
                }
            }
        }
    };

    // 'cell:changed' event. Ignored for other grids. While a local toggle of the same cell is in flight, the event
    // is kept for later (it may be the server echo of our own optimistic toggle, see toggleCell).
    const applyCellChange = (event) => {
        if (!event) return false;
        // first of all: the grid may be loading and not selected yet
        recordCellChange(event.gridId, event.cellId, event.isChecked);
        if (!isSelectedGrid(event.gridId)) return false;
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
        const load = startLoad(gridId);
        try {
            const grid = await twobingoApi.getGridById(gridId);
            if (isSelectedGrid(gridId)) {
                applyLoad(load, grid);
            }
            return grid;
        } catch (err) {
            console.error('Error refreshing grid:', err);
            // too late: another grid is open, or a newer load worked
            if (isSelectedGrid(gridId) && load.number > appliedLoadNumber) {
                error.value = err.message;
                refreshError.value = { gridId, error: err };
            }
            return null;
        } finally {
            loadsInFlight.delete(load);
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
            error.value = err.message;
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
        refreshError,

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
