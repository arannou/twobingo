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

onBeforeMount(() => {
  if (gridStore.selectedGrid?.id) {
      mode.value = 'edit'
      loadGridData(gridStore.selectedGrid)
    } else {
      if (route.query.gridId) {
        const gridId = parseInt(route.query.gridId)
        gridStore.fetchGridById(gridId).then((gridToEdit) => {
          if (gridToEdit) {
            mode.value = 'edit'

            loadGridData(gridToEdit)
          } else {
            console.warn('No grid found with id from route query:', route.query.gridId)
          }
        })

      }
      mode.value = 'create'
    }
  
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
    return gridStore.createGrid(editedGrid.value).then(() => {
      toastStore.success(t('toast.gridCreated', { name }))
      router.push('/')
    }).catch(e => {
      toastStore.error(e?.message ?? e)
    })
  } else if (mode.value === 'edit') {
    const gridId = gridStore.selectedGrid.id
    const joinModeChanged = canEditCreatorSettings.value && editedGrid.value.joinMode !== savedJoinMode.value
    return gridStore.updateGrid(gridId, editedGrid.value).then(() => {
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
  gridStore.selectedGrid = null
})
</script>

<template>
  <div class="grid-editor">
    <form class="panel form" @submit.prevent="submit()">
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

    <div class="panel preview">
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
  display: grid;
  grid-template-columns: 22rem minmax(0, 1fr);
  align-items: start;
  gap: 1.25rem;

  .form {
    display: flex;
    flex-direction: column;
    gap: 0.75rem;
    text-align: left;

    label {
      display: block;
      margin-bottom: 0.2rem;
      font-weight: 700;
    }

    input,
    textarea,
    select {
      width: 100%;
    }

    textarea {
      display: block;
      min-height: 5rem;
      resize: vertical;
    }

    .button-group {
      margin: 0.5rem 0 0.25rem;
    }

    .banner {
      margin: 0;
    }
  }
}

.grid-preview {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-top: 1rem;
  --cell-radius: var(--radius-small);
  --cell-padding: 0.35rem;

  // a circle, or a pill when the cell is taller than wide
  &.theme-round {
    --cell-radius: 100rem;
    // keeps the first and the last line out of the curve
    --cell-padding: 0.8rem 0.35rem;
  }
}

.grid-container {
  --size: 3;
  // height of a cell for a width of 1; a very long text makes its row taller instead of being cut
  --cell-height: 1;
  --gap: 0.6rem;
  // the width gives the size of the cells and of their text (cqi).
  // On a big screen, the whole grid stays visible without scrolling.
  container-type: inline-size;
  position: relative;
  display: grid;
  grid-template-columns: repeat(var(--size), minmax(0, 1fr));
  gap: var(--gap);
  width: min(100%, max(30rem, 100vh - 13.5rem));
  padding-bottom: 3px;

  &.size-4 {
    --size: 4;
  }

  &.size-5 {
    --size: 5;
  }

  // the colours of variables.js, saved with the grid. The ink of the stamps is chosen to be seen on each one.
  &.color-black-and-white {
    --cell-bg: #fff;
    --cell-border: #6b6485;
    --ink: #ff7ab5;
  }

  &.color-green {
    --cell-bg: #aaffaa;
    --cell-border: #2c8a3c;
    --ink: #b58cff;
  }

  &.color-blue {
    --cell-bg: #aaaaff;
    --cell-border: #4a45b5;
    --ink: #ffd23f;
  }

  .grid-cell {
    display: grid;
    min-width: 0;
    min-height: calc((100cqi - (var(--size) - 1) * var(--gap)) / var(--size) * var(--cell-height));
  }
}

@media (max-width: variables.$breakPointBig) {
  .grid-editor {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: variables.$breakPointMedium) {
  .grid-editor .preview {
    padding: 0.75rem 0.35rem;
  }

  // a phone has more height than width: taller cells are easier to read and to touch
  .grid-preview {
    --cell-padding: 0.25rem 1px;
    --cell-font-min: 11px;

    &.theme-round {
      --cell-padding: 0.8rem 1px;
    }
  }

  .grid-container {
    --gap: 0.4rem;

    &.size-4 {
      --cell-height: 1.2;
    }

    &.size-5 {
      --cell-height: 1.35;
    }
  }
}
</style>
