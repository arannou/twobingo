<script setup>
import { useRouter, useRoute } from 'vue-router'
import { computed, onBeforeMount, ref, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { useUserStore } from '../../stores/user'
import { useGridStore } from '../../stores/grid'
import { useToastStore } from '../../stores/toasts'
import CellComponent from './CellComponent.vue'

import { THEMES, COLORS } from '../../variables'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const gridStore = useGridStore()
const toastStore = useToastStore()
const { t } = useI18n()
const mode = ref('create')


// key of the validation error in the locale files (translated in the template, so it follows the language)
const error = ref(null)



const editedGrid = ref({
      name: '',
      description: '',
      size: 3,
      theme: THEMES[0],
      gridColor: COLORS[0],
      joinMode: 'OPEN',
      cellOrder: 'FIXED',
  })

const JOIN_MODES = ['OPEN', 'APPROVAL']
// TB-20: RANDOM = each player sees the cells in their own order; the preview always shows the fixed order
const CELL_ORDERS = ['FIXED', 'RANDOM']
// join mode as saved in backend, to only call the dedicated endpoint when it changed
const savedJoinMode = ref(null)

// join mode and cell order are creator-only settings
const canEditCreatorSettings = computed(() =>
  mode.value === 'create' ||
  (!!userStore.currentUser.username && editedGrid.value.creatorUsername === userStore.currentUser.username)
)

// the cells do not move any more when a game is started (TB-20). Same rule as GridService in the backend:
// a size change also gives another random order
const isGameStarted = ref(false)
const isSizeLocked = ref(false)

// set at unmount: a grid that arrives later must be ignored
let isUnmounted = false

const openGrid = (grid) => {
  mode.value = 'edit'
  loadGridData(grid)
}

// the route decides what is edited, not the grid left in the store by another page (TBBUG-019)
onBeforeMount(() => {
  if (route.name === 'GridCreator') {
    gridStore.selectedGrid = null
    return
  }
  const gridId = parseInt(route.query.gridId)
  const selected = gridStore.selectedGrid
  if (selected?.id && (!gridId || String(selected.id) === String(gridId))) {
    openGrid(selected)
    return
  }
  gridStore.selectedGrid = null
  if (!gridId) return
  gridStore.fetchGridById(gridId).then((gridToEdit) => {
    if (isUnmounted) {
      // forget the late grid, except when its own player page is open now
      if (gridToEdit && gridStore.selectedGrid?.id === gridToEdit.id &&
        String(route.params.gridId) !== String(gridToEdit.id)) {
        gridStore.selectedGrid = null
      }
    } else if (gridToEdit) {
      openGrid(gridToEdit)
    } else {
      console.warn('No grid found with id from route query:', route.query.gridId)
    }
  })
})

const loadGridData = (data) => {
      editedGrid.value = { ...data };
      editedGrid.value.joinMode = data.joinMode || 'OPEN';
      editedGrid.value.cellOrder = data.cellOrder || 'FIXED';
      savedJoinMode.value = editedGrid.value.joinMode;
      isGameStarted.value = (data.cells ?? []).some(cell => cell.isChecked);
      isSizeLocked.value = isGameStarted.value && editedGrid.value.cellOrder === 'RANDOM';
      // find color object from COLORS array that matches the gridColor name
      const colorObj = COLORS.find(color => color.name === data.color)
      if (colorObj) {
        editedGrid.value.gridColor = colorObj;
      } else {
        editedGrid.value.gridColor = COLORS[0];
      }
  }


const cellsByPosition = computed(() => {
  if (!editedGrid.value.cells) return {};
  let byPos = {}
  for (let cell of editedGrid.value.cells) {
    byPos[cell.position] = cell;
  }
  return byPos;
})

const handleCellUpdate = (cellIndex, cellData) => {
    if (!editedGrid.value) return;
    if (!editedGrid.value.cells) {
        editedGrid.value.cells = [];
        editedGrid.value.cells.push({ content: cellData.content, checked: false, position: cellIndex });
        return;
    }
    const updatedCells = editedGrid.value.cells.map(cell => {
      if (cell.position === cellIndex) {
        cell.content = cellData.content;
      }
      return cell;
    });
    // if cell with position cellIndex doesn't exist, add it
    if (!editedGrid.value.cells.some(cell => cell.position === cellIndex)) {
        editedGrid.value.cells.push({ content: cellData.content, checked: false, position: cellIndex });
    } else {
        editedGrid.value.cells = updatedCells;
    }

}

const validateGrid = () => {
  error.value = null
  if (!editedGrid.value.name) {
    error.value = 'gridEditor.errors.nameRequired'
    return false
  }
  if (editedGrid.value.size < 3 || editedGrid.value.size > 5) {
    error.value = 'gridEditor.errors.sizeRange'
    return false
  }
  if (!editedGrid.value.cells) {
    error.value = 'gridEditor.errors.cellsRequired'
    return false
  }
  return true
}

// the cells outside a smaller size stay in the form, in case the bigger size is chosen again,
// but they are not saved (TBBUG-020)
const gridToSave = () => {
  const cellCount = parseInt(editedGrid.value.size) ** 2
  return { ...editedGrid.value, cells: editedGrid.value.cells.filter((cell) => cell.position <= cellCount) }
}

const submit = () => {
  if (!validateGrid()) {
    return
  }
  if (!editedGrid.value.gridColor) {
    editedGrid.value.gridColor = COLORS[0]
  }
  // success and API errors are shown as toasts (TB-12); validation errors stay in the form
  const name = editedGrid.value.name
  if (mode.value === 'create') {
    return gridStore.createGrid(gridToSave()).then(() => {
      toastStore.success(t('toast.gridCreated', { name }))
      router.push('/')
    }).catch(e => {
      toastStore.error(e?.message ?? e)
    })
  } else if (mode.value === 'edit') {
    const gridId = editedGrid.value.id
    const joinModeChanged = canEditCreatorSettings.value && editedGrid.value.joinMode !== savedJoinMode.value
    return gridStore.updateGrid(gridId, gridToSave()).then(() => {
      if (joinModeChanged) {
        return gridStore.setJoinMode(gridId, editedGrid.value.joinMode)
      }
    }).then(() => {
      toastStore.success(t('toast.gridUpdated', { name }))
      router.push('/')
    }).catch(e => {
      toastStore.error(e?.message ?? e)
    })
  }
}
// Before unmount, reset the selected grid in the store to avoid stale data when creating a new grid after editing
onBeforeUnmount(() => {
  isUnmounted = true
  gridStore.selectedGrid = null
})
</script>

<template>
  <div class="grid-editor">
    <form class="form" @submit.prevent="submit()">
      <div class="name-input">
        <label for="grid-name">{{ t('gridEditor.name') }}</label>
        <input type="text" name="grid-name" id="grid-name" maxlength="255" v-model="editedGrid.name" :placeholder="t('gridEditor.name')" autocomplete="off">
      </div>
      <div class="description-input">
        <label for="grid-description">{{ t('gridEditor.description') }}</label>
        <textarea name="grid-description" id="grid-description" maxlength="1000" v-model="editedGrid.description" :placeholder="t('gridEditor.descriptionPlaceholder')"></textarea>
      </div>
      <div class="size-selection">
        <label for="grid-size">{{ t('gridEditor.size') }}</label>
        <select name="grid-size" id="grid-size" v-model="editedGrid.size" :disabled="isSizeLocked"
          :aria-describedby="isSizeLocked ? 'cell-order-locked' : null">
          <option value="3">3x3</option>
          <option value="4">4x4</option>
          <option value="5">5x5</option>
        </select>
      </div>
      <div class="theme-selection">
        <label for="grid-theme">{{ t('gridEditor.theme') }}</label>
        <select name="grid-theme" id="grid-theme" v-model="editedGrid.theme">
          <option v-for="theme in THEMES" :value="theme">
            {{ theme }}
          </option>
        </select>
      </div>
      <div class="color-selection">
        <label for="grid-color">{{ t('gridEditor.color') }}</label>
        <select name="grid-color" id="grid-color" v-model="editedGrid.gridColor">
          <option v-for="color in COLORS" :value="color">
            {{ color.name }}
          </option>
        </select>
      </div>

      <div v-if="canEditCreatorSettings" class="join-mode-selection">
        <label for="grid-join-mode">{{ t('gridEditor.joinMode') }}</label>
        <select name="grid-join-mode" id="grid-join-mode" v-model="editedGrid.joinMode">
          <option v-for="joinMode in JOIN_MODES" :key="joinMode" :value="joinMode">
            {{ t('gridEditor.joinModes.' + joinMode) }}
          </option>
        </select>
      </div>

      <div v-if="canEditCreatorSettings" class="cell-order-selection">
        <label for="grid-cell-order">{{ t('gridEditor.cellOrder') }}</label>
        <select name="grid-cell-order" id="grid-cell-order" v-model="editedGrid.cellOrder" :disabled="isGameStarted"
          :aria-describedby="isGameStarted ? 'cell-order-locked' : null">
          <option v-for="cellOrder in CELL_ORDERS" :key="cellOrder" :value="cellOrder">
            {{ t('gridEditor.cellOrders.' + cellOrder) }}
          </option>
        </select>
        <small v-if="isGameStarted" id="cell-order-locked">
          {{ t(isSizeLocked ? 'gridEditor.orderAndSizeLocked' : 'gridEditor.orderLocked') }}
        </small>
      </div>

      <div class="button-group">
        <button type="submit" class="primary">{{ t('gridEditor.save') }}</button>
        <button type="button" @click="router.push('/')">{{ t('gridEditor.cancel') }}</button>
      </div>
      <div v-if="error" class="banner error-message" role="alert">{{ t(error) }}</div>

    </form>

    <div class="preview">
      <h2 class="section-title">{{ t('gridEditor.preview') }}</h2>
      <div class="grid-preview" :class="'theme-' +editedGrid.theme" >
        <div class="grid-container" :class="'size-' +editedGrid.size + ' color-' + editedGrid.gridColor.name.toLowerCase().replace(/\s/g, '-')">
        <div v-for="n in parseInt(editedGrid.size)*parseInt(editedGrid.size)" :key="'row-' + n" class="grid-cell">
            <CellComponent :data="cellsByPosition[n]" :position="n" @update:cell="(cellData)  => handleCellUpdate(n, cellData)"/>
        </div>
        </div>
      </div>
    </div>



  </div>
</template>

<style lang="scss">

@use "./../../variables.scss";

.grid-editor {
  display: flex;
  flex-direction: row;
  gap: 20px;
  height: 100%;

  .form {
    background-color: var(--bg-highlight);
    height: 100%;
    border-top-left-radius: 20px;
    border-bottom-left-radius: 20px;

    label {
      display: block;
      margin-top: 5px;
    }
  }

  .button-group {
    justify-content: center;
  }
}


.grid-preview {
  display: flex;
  flex-direction: column;
  align-items: center;

  &.theme-round .grid-cell {
    border-radius: 50%;
  }
}

.grid-cell {
  font-size: 10px;
  line-height: normal;
  word-break: break-word;
}

.grid-container {
  display: grid;
  gap: 5px;
  padding: 10px;

  &.size-3 {
    grid-template-columns: repeat(3, 1fr);
    grid-template-rows: repeat(3, 1fr);
  }

  &.size-4 {
    grid-template-columns: repeat(4, 1fr);
    grid-template-rows: repeat(4, 1fr);
  }

  &.size-5 {
    grid-template-columns: repeat(5, 1fr);
    grid-template-rows: repeat(5, 1fr);
  }

  .grid-cell {
    --focus: var(--text-on-light);
    background-color: var(--cell-bg);
  }

  &.color-black-and-white .grid-cell {
    --cell-bg: #fff;
    color: #000;
  }

  &.color-green .grid-cell {
    --cell-bg: #aaffaa;
    color: #000;
  }

  &.color-blue .grid-cell {
    --cell-bg: #aaaaff;
    color: #000;
  }

  .grid-cell:has(.checked) {
    // darker background; the text and the checkbox keep their full contrast
    background-color: color-mix(in srgb, var(--cell-bg) 70%, #404040);
  }
}

@media (max-width: variables.$breakPointSmall) {
  .grid-editor {
    flex-direction: column;

    .form {
      border-top-right-radius: 20px;
      border-bottom-left-radius: 0px;
    }
  }
}
</style>