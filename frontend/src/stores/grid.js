import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { twobingoApi } from '../services/api';

export const useGridStore = defineStore('grid', () => {
    // State
    const grids = ref([]);
    const selectedGrid = ref(null);
    const loading = ref(false);
    const error = ref(null);
    // dashboard view: false = active grids, true = archived grids
    const filterArchived = ref(false);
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

    // cell ids with a local toggle request in flight, with the number of requests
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

    // check / un-check a cell of the selected grid: optimistic update, reverted if the request fails
    const toggleCell = async (cellId, isChecked) => {
        const previous = selectedGrid.value?.cells?.find((cell) => String(cell.id) === String(cellId))?.isChecked;
        setCellChecked(cellId, isChecked);
        const key = String(cellId);
        pendingCellToggles.set(key, (pendingCellToggles.get(key) || 0) + 1);
        error.value = null;
        try {
            await twobingoApi.updateCell(cellId, { checked: isChecked });
            return true;
        } catch (err) {
            error.value = err.message;
            console.error('Error updating cell:', err);
            setCellChecked(cellId, previous);
            return false;
        } finally {
            const count = pendingCellToggles.get(key) - 1;
            if (count > 0) {
                pendingCellToggles.set(key, count);
            } else {
                pendingCellToggles.delete(key);
            }
        }
    };

    // 'cell:changed' event. Ignored for other grids, and while a local toggle of the same cell is in flight
    // (the server echo of our own optimistic toggle must not be applied twice).
    const applyCellChange = (event) => {
        if (!event || !isSelectedGrid(event.gridId)) return false;
        if (pendingCellToggles.has(String(event.cellId))) return false;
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
        participations,
        infoMessage,

        // Computed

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
