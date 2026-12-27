<script setup>
import { useRoute, useRouter } from 'vue-router'
import { computed, ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { useUserStore } from '../../stores/user'
import { useGridStore, isGridComplete, isGridFull } from '../../stores/grid'
import { useNotificationStore } from '../../stores/notifications';
import { INVALID_TOKEN_CODE } from '../../services/apiError'
import CellComponent from './CellComponent.vue'
import GridParticipants from './GridParticipants.vue'

import { THEMES, COLORS } from '../../variables'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const gridStore = useGridStore()
const { t } = useI18n()
const notificationStore = useNotificationStore();


const playedGrid = ref({
      name: '',
      description: '',
      size: 3,
      theme: THEMES[0],
      gridColor: COLORS[0],
  })

const routeGridId = computed(() => route.params.gridId ? parseInt(route.params.gridId) : null)

const loadGridData = (data) => {
      playedGrid.value = { ...data };
      // find color object from COLORS array that matches the gridColor name
      const colorObj = COLORS.find(color => color.name === data.color)
      if (colorObj) {
        playedGrid.value.gridColor = colorObj;
      } else {
        playedGrid.value.gridColor = COLORS[0];
      }

  }

// TB-20: a usable display order holds every cell position (from 1) exactly once
const hasDisplayOrder = (grid) => {
  const cellCount = parseInt(grid.size) ** 2
  return Array.isArray(grid.displayOrder) && grid.displayOrder.length === cellCount &&
    new Set(grid.displayOrder).size === cellCount &&
    grid.displayOrder.every((position) => Number.isInteger(position) && position >= 1 && position <= cellCount)
}

// the grid cannot be opened: not found, or the player is pending / removed (TBBUG-008)
const loadFailed = ref(false)

// select the grid in the store if needed; false when it cannot be loaded
const loadGrid = async (gridId) => {
  const selected = gridStore.selectedGrid
  // the responses of write requests have no display order: a random grid must then be fetched again (TB-20)
  const isOrderMissing = selected?.cellOrder === 'RANDOM' && !hasDisplayOrder(selected)
  if (String(selected?.id) !== String(gridId) || isOrderMissing) {
    const gridToPlay = await gridStore.fetchGridById(gridId)
    if (!gridToPlay) {
      console.warn('No grid found with id from route:', gridId)
      return false
    }
  }
  return true
}

// the grid opening in progress, or null; a late end of an older one is ignored (TBBUG-024)
let opening = null

const openGrid = (gridId) => {
  loadFailed.value = false
  const current = loadGrid(gridId).then((isLoaded) => {
    if (opening !== current) return
    opening = null
    loadFailed.value = !isLoaded
  })
  opening = current
}

// the displayed grid follows the store, which receives the real-time changes
watch(() => gridStore.selectedGrid, (grid) => {
  if (grid && String(grid.id) === String(routeGridId.value)) {
    loadGridData(grid)
  }
}, { deep: true, immediate: true })

// ---- real-time sync (TB-09) ----
// id of the grid room this view is in; kept apart from the route, which can change before unmount
let roomGridId = null

const enterRoom = (gridId) => {
  if (roomGridId !== null && roomGridId !== gridId) {
    notificationStore.leaveGridRoom(roomGridId)
  }
  roomGridId = gridId
  // no-op while disconnected: onSocketConnect joins the room when the socket connects
  notificationStore.joinGridRoom(gridId)
}

const leaveRoom = () => {
  notificationStore.leaveGridRoom(roomGridId)
  roomGridId = null
}

// reload the grid of the room. The store only reloads a selected grid, so wait for the end of the first load
const resync = async () => {
  const gridId = roomGridId
  if (gridId === null) return
  if (opening) {
    await opening
    if (roomGridId !== gridId) return
  }
  gridStore.refreshGrid(gridId)
}

const isRoomGrid = (gridId) => roomGridId !== null && String(gridId) === String(roomGridId)

// back to the dashboard with a message. The room is left at once, so this is done only once
const exitGrid = (messageKey) => {
  gridStore.infoMessage = t(messageKey, { name: playedGrid.value.name })
  leaveRoom()
  router.push('/')
}

const onCellChanged = (event) => {
  gridStore.applyCellChange(event)
}

const onGridUpdated = (event) => {
  if (isRoomGrid(event?.gridId)) resync()
}

// the creator deleted the grid: tell the player and go back to the dashboard
const onGridDeleted = (event) => {
  if (!isRoomGrid(event?.gridId)) return
  gridStore.removeDeletedGrid(event.gridId)
  exitGrid('gridPlayer.gridDeleted')
}

// the creator kicked or banned this player (TB-22): the server already took the socket out of the
// room; tell the player and go back to the dashboard
const leaveRemovedGrid = (event, messageKey) => {
  if (!isRoomGrid(event?.gridId)) return
  gridStore.leaveKickedGrid(event.gridId)
  exitGrid(messageKey)
}
const onGridKicked = (event) => leaveRemovedGrid(event, 'gridPlayer.kicked')
const onGridBanned = (event) => leaveRemovedGrid(event, 'gridPlayer.banned')

// all the cells are checked (TB-21): the banner follows the cells, so resync them in case an event was missed
const onGridCompleted = (event) => {
  if (isRoomGrid(event?.gridId)) resync()
}

// the deletion or the kick happened while the socket was closed: the reload is refused (TBBUG-025).
// Other errors (network, server) do not close the grid
watch(() => gridStore.refreshError, (failure) => {
  if (!failure) return
  const { gridId, error } = failure
  if (error.status === 404) {
    onGridDeleted({ gridId })
  } else if (error.status === 401 || error.status === 403 || error.code === INVALID_TOKEN_CODE) {
    leaveRemovedGrid({ gridId }, 'gridPlayer.accessLost')
  }
})

// first connection or reconnection: join the room again and resync over REST
const onSocketConnect = () => {
  if (roomGridId === null) return
  notificationStore.joinGridRoom(roomGridId)
  resync()
}

// the server refuses the token, e.g. of a guest whose only grid was deleted: 'connect' never comes.
// Other connection errors (server down) are retried by the socket
const onSocketRefused = (error) => {
  if (error?.message === 'Unauthorized') resync()
}

onMounted(() => {
  notificationStore.onEvent('cell:changed', onCellChanged)
  notificationStore.onEvent('grid:updated', onGridUpdated)
  notificationStore.onEvent('grid:deleted', onGridDeleted)
  notificationStore.onEvent('grid:kicked', onGridKicked)
  notificationStore.onEvent('grid:banned', onGridBanned)
  notificationStore.onEvent('grid:completed', onGridCompleted)
  notificationStore.onEvent('connect', onSocketConnect)
  notificationStore.onEvent('connect_error', onSocketRefused)
  if (routeGridId.value) {
    enterRoom(routeGridId.value)
    openGrid(routeGridId.value)
  }
})

// same component, other grid (e.g. /play/1 -> /play/2)
watch(routeGridId, (newId) => {
  if (!newId) {
    leaveRoom()
    return
  }
  enterRoom(newId)
  openGrid(newId)
})

onBeforeUnmount(() => {
  leaveRoom()
  notificationStore.offEvent('cell:changed', onCellChanged)
  notificationStore.offEvent('grid:updated', onGridUpdated)
  notificationStore.offEvent('grid:deleted', onGridDeleted)
  notificationStore.offEvent('grid:kicked', onGridKicked)
  notificationStore.offEvent('grid:banned', onGridBanned)
  notificationStore.offEvent('grid:completed', onGridCompleted)
  notificationStore.offEvent('connect', onSocketConnect)
  notificationStore.offEvent('connect_error', onSocketRefused)
})

const isCreator = computed(() =>
  !!userStore.currentUser.username && playedGrid.value.creatorUsername === userStore.currentUser.username
)

// TB-21: all the cells are checked, the players won together
const isComplete = computed(() => isGridComplete(playedGrid.value))

// a grid with empty cells cannot be played until the creator fills them (decision 2026-12-19 #2)
const hasEmptyCells = computed(() => !!playedGrid.value.id && !isGridFull(playedGrid.value))

// archived grids stay visible but read-only; same for a grid with empty cells
const isReadonly = computed(() => !!playedGrid.value.isArchived || hasEmptyCells.value)

const cellsByPosition = computed(() => {
  if (!playedGrid.value.cells) return {};
  let byPos = {}
  for (let cell of playedGrid.value.cells) {
    byPos[cell.position] = cell;
  }
  return byPos;
})

// position of the cell shown in each place of the grid: the player's own order for a random grid (TB-20)
const displayedPositions = computed(() => {
  const grid = playedGrid.value
  if (grid.cellOrder === 'RANDOM' && hasDisplayOrder(grid)) return grid.displayOrder
  return Array.from({ length: parseInt(grid.size) ** 2 }, (_, index) => index + 1)
})

const onCellCheck = (cellPosition, isChecked) => {
    if (isReadonly.value) return;
    const cell = cellsByPosition.value[cellPosition];
    if (!cell) return;
    // optimistic update in the store, reverted if the request fails
    gridStore.toggleCell(cell.id, isChecked)
}

</script>

<template>
  <div v-if="loadFailed" class="grid-player">
    <p class="banner error-message not-allowed" role="alert">{{ t('gridPlayer.notAllowed') }}</p>
  </div>
  <div v-else class="grid-player">
    <div class="player">
      <h2 class="section-title">{{ playedGrid.name }}</h2>
      <p>{{ playedGrid.description }}</p>
      <div role="status">
        <p v-if="playedGrid.isArchived" class="banner info-message">{{ t('gridPlayer.archivedReadonly') }}</p>
        <p v-else-if="hasEmptyCells" class="banner info-message">{{ t('gridPlayer.emptyCells') }}</p>
      </div>
      <p class="completed-status" role="status" aria-live="polite">
        <span v-if="isComplete" class="banner completed-message">{{ t('gridPlayer.completed') }}</span>
      </p>
      <div class="grid-preview" :class="'theme-' +playedGrid.theme" >
        <div class="grid-container" :class="'size-' +playedGrid.size + ' color-' + playedGrid.gridColor.name.toLowerCase().replace(/\s/g, '-')">
        <!-- the key follows the cell; the position is the place the player sees, used to name an empty cell -->
        <div v-for="(cellPosition, index) in displayedPositions" :key="'cell-' + cellPosition" class="grid-cell">
            <CellComponent :data="cellsByPosition[cellPosition]" :position="index + 1" :editable="false" :readonly="isReadonly" @check="(isChecked)  => onCellCheck(cellPosition, isChecked)"/>
        </div>
        </div>
      </div>
    </div>
    <div class="participants">
      <GridParticipants v-if="playedGrid.id" :grid-id="playedGrid.id" :is-creator="isCreator"
        :join-mode="playedGrid.joinMode" />
    </div>
  </div>
</template>

<style lang="scss">

@use "./../../variables.scss";

.grid-player {
  display: flex;
  flex-direction: row;
  gap: 20px;
  height: 100%;
  justify-content: space-between;

  .participants {
    background-color: var(--bg-highlight);
    height: 100%;
    border-top-left-radius: 20px;
    border-bottom-left-radius: 20px;
  }

    .player {
        flex-grow: 2;
    }

  .completed-status {
    margin: 0;
  }

  .completed-message {
    display: block;
    background-color: var(--accent-bg);
    border: 1px solid var(--accent-border);
    color: var(--text-h);
    font-weight: bold;
  }

}


@media (max-width: variables.$breakPointSmall) {
  .grid-player {
    flex-direction: column;

    .participants {
      border-top-right-radius: 20px;
      border-bottom-left-radius: 0px;
    }
  }
}
</style>