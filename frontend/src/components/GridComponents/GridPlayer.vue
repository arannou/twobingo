<script setup>
import { useRoute, useRouter } from 'vue-router'
import { computed, ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { useUserStore } from '../../stores/user'
import { useGridStore, isGridComplete, isGridFull } from '../../stores/grid'
import { useNotificationStore } from '../../stores/notifications';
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

const openGrid = async (gridId) => {
  if (!gridId) return
  loadFailed.value = false
  const selected = gridStore.selectedGrid
  // the responses of write requests have no display order: a random grid must then be fetched again (TB-20)
  const isOrderMissing = selected?.cellOrder === 'RANDOM' && !hasDisplayOrder(selected)
  if (String(selected?.id) !== String(gridId) || isOrderMissing) {
    const gridToPlay = await gridStore.fetchGridById(gridId)
    if (!gridToPlay) {
      console.warn('No grid found with id from route:', gridId)
      loadFailed.value = true
    }
  }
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

const onCellChanged = (event) => {
  gridStore.applyCellChange(event)
}

const onGridUpdated = (event) => {
  if (event && roomGridId !== null && String(event.gridId) === String(roomGridId)) {
    gridStore.refreshGrid(roomGridId)
  }
}

// the creator deleted the grid: tell the player and go back to the dashboard
const onGridDeleted = (event) => {
  if (!event || roomGridId === null || String(event.gridId) !== String(roomGridId)) return
  gridStore.removeDeletedGrid(event.gridId)
  gridStore.infoMessage = t('gridPlayer.gridDeleted', { name: playedGrid.value.name })
  router.push('/')
}

// the creator kicked or banned this player (TB-22): the server already took the socket out of the
// room; tell the player and go back to the dashboard
const leaveRemovedGrid = (event, messageKey) => {
  if (!event || roomGridId === null || String(event.gridId) !== String(roomGridId)) return
  gridStore.leaveKickedGrid(event.gridId)
  gridStore.infoMessage = t(messageKey, { name: playedGrid.value.name })
  router.push('/')
}
const onGridKicked = (event) => leaveRemovedGrid(event, 'gridPlayer.kicked')
const onGridBanned = (event) => leaveRemovedGrid(event, 'gridPlayer.banned')

// all the cells are checked (TB-21): the banner follows the cells, so resync them in case an event was missed
const onGridCompleted = (event) => {
  if (event && roomGridId !== null && String(event.gridId) === String(roomGridId)) {
    gridStore.refreshGrid(roomGridId)
  }
}

// first connection or reconnection: join the room again and resync over REST
const onSocketConnect = () => {
  if (roomGridId === null) return
  notificationStore.joinGridRoom(roomGridId)
  gridStore.refreshGrid(roomGridId)
}

onMounted(() => {
  notificationStore.onEvent('cell:changed', onCellChanged)
  notificationStore.onEvent('grid:updated', onGridUpdated)
  notificationStore.onEvent('grid:deleted', onGridDeleted)
  notificationStore.onEvent('grid:kicked', onGridKicked)
  notificationStore.onEvent('grid:banned', onGridBanned)
  notificationStore.onEvent('grid:completed', onGridCompleted)
  notificationStore.onEvent('connect', onSocketConnect)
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
  <div v-if="loadFailed" class="panel panel-narrow">
    <p class="banner error-message not-allowed" role="alert">{{ t('gridPlayer.notAllowed') }}</p>
  </div>
  <div v-else class="grid-player">
    <div class="panel player">
      <h2 class="section-title">{{ playedGrid.name }}</h2>
      <p>{{ playedGrid.description }}</p>
      <div role="status">
        <p v-if="playedGrid.isArchived" class="banner info-message">{{ t('gridPlayer.archivedReadonly') }}</p>
        <p v-else-if="hasEmptyCells" class="banner info-message">{{ t('gridPlayer.emptyCells') }}</p>
      </div>
      <p class="completed-status" role="status" aria-live="polite">
        <span v-if="isComplete" class="banner completed-message">{{ t('gridPlayer.completed') }}</span>
      </p>
      <!-- pieces of paper that fall once -->
      <div v-if="isComplete" class="confetti" aria-hidden="true"><span v-for="n in 24" :key="n"></span></div>
      <div class="grid-preview" :class="'theme-' +playedGrid.theme" >
        <div class="grid-container" :class="'size-' +playedGrid.size + ' color-' + playedGrid.gridColor.name.toLowerCase().replace(/\s/g, '-')">
        <!-- the key follows the cell; the position is the place the player sees, used to name an empty cell -->
        <div v-for="(cellPosition, index) in displayedPositions" :key="'cell-' + cellPosition" class="grid-cell">
            <CellComponent :data="cellsByPosition[cellPosition]" :position="index + 1" :editable="false" :readonly="isReadonly" @check="(isChecked)  => onCellCheck(cellPosition, isChecked)"/>
        </div>
        </div>
      </div>
    </div>
    <div class="panel participants">
      <GridParticipants v-if="playedGrid.id" :grid-id="playedGrid.id" :is-creator="isCreator"
        :join-mode="playedGrid.joinMode" />
    </div>
  </div>
</template>

<style lang="scss">

@use "./../../variables.scss";

.grid-player {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 20rem;
  align-items: start;
  gap: 1.25rem;

  .player > p {
    overflow-wrap: anywhere;
  }

  [role="status"] .banner {
    margin: 0.75rem 0 0;
  }

  .completed-message {
    display: flex;
    align-items: center;
    justify-content: center;
    background: var(--warning);
    font: 600 1.2rem/1.3 var(--title-font);
    animation: completed 0.6s ease-out;

    // two balls on each side of the text
    &::before, &::after {
      content: "";
      flex-shrink: 0;
      width: 0.6em;
      height: 0.6em;
      margin: 0 0.9em;
      border-radius: 50%;
      background: var(--ball-2);
      box-shadow: 0.5em -0.35em 0 var(--ball-3);
    }
  }
}

.confetti {
  position: fixed;
  inset: 0;
  z-index: 20;
  overflow: hidden;
  pointer-events: none;

  span {
    position: absolute;
    top: -1.5rem;
    width: 0.7rem;
    height: 1.1rem;
    border-radius: 0.2rem;
    background: var(--ball-1);
    animation: confetti 2.6s ease-in both;

    &:nth-child(3n + 1) {
      height: 0.8rem;
      border-radius: 50%;
      background: var(--ball-2);
    }

    &:nth-child(3n + 2) {
      background: var(--ball-3);
    }

    @for $i from 1 through 24 {
      &:nth-child(#{$i}) {
        left: #{($i * 37) % 100}#{"%"};
        animation-delay: #{($i * 7) % 10 * 0.12}s;
      }
    }
  }
}

@keyframes confetti {
  to { transform: translate(2rem, 105vh) rotate(680deg); }
}

@keyframes completed {
  0% { transform: scale(0.6) rotate(-3deg); }
  60% { transform: scale(1.06) rotate(2deg); }
}

@media (prefers-reduced-motion: reduce) {
  .confetti {
    display: none;
  }
}

// not enough width for both: the players go below the grid
@media (max-width: variables.$breakPointBig) {
  .grid-player {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: variables.$breakPointMedium) {
  // the grid gets all the width it can
  .grid-player .player {
    padding: 0.75rem 0.35rem;
  }
}
</style>
