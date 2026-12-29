<script setup>
import { computed, nextTick, ref, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'

const { t } = useI18n()

const props = defineProps({
  data: Object,
  // position of the cell in the grid, from 1
  position: Number,
  // true: the text can be edited; false: the cell can be checked
  editable: {
    type: Boolean,
    default: true
  },
  // read-only cells cannot be checked nor edited (e.g. archived grid)
  readonly: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['update:cell', 'check'])

const editedCell = ref({
  content: null,
  isChecked: false
})

// also follows the changes that come from outside (e.g. another player)
watch(() => props.data, (newData) => {
  if (newData) {
    editedCell.value.content = newData.content ?? ''
    editedCell.value.isChecked = newData.isChecked ?? false
  }
}, { immediate: true })

const isChecked = computed(() => editedCell.value.isChecked)

// a cell without data shows its position
const text = computed(() => editedCell.value.content ?? props.position)

// size of a character, as a part of the cell width (TB-25): the longest word must fit in one line,
// and all the words in the cell. The style sets the smallest and the biggest size.
const textScale = computed(() => {
  const content = String(text.value ?? '')
  const longestWord = Math.max(1, ...content.split(/\s+/).map((word) => word.length))
  return Math.min(1 / (0.64 * longestWord), 1 / Math.sqrt(content.length || 1)).toFixed(3)
})

const hasContent = computed(() => !!editedCell.value.content?.trim())
const checkLabel = computed(() => hasContent.value ? null : t('cell.label', { position: props.position }))
const editLabel = computed(() => hasContent.value
  ? t('cell.edit', { position: props.position, content: editedCell.value.content })
  : t('cell.editEmpty', { position: props.position }))

const onCheck = (evt) => {
  editedCell.value.isChecked = evt.target.checked
  emit('check', editedCell.value.isChecked)
}

const editInput = useTemplateRef('editInput')
const editButton = useTemplateRef('editButton')
const mode = ref('read') // or 'edit'

// text before the edition, to restore it with Escape
let contentBeforeEdition = null

const openEdition = async () => {
  contentBeforeEdition = editedCell.value.content
  mode.value = 'edit'
  await nextTick()
  editInput.value?.focus()
}

// hiding the input also triggers a blur: only the first call closes the edition
const closeEdition = () => {
  if (mode.value !== 'edit') return
  mode.value = 'read'
  emit('update:cell', editedCell.value)
}

// nothing is emitted: the text did not change
const cancelEdition = () => {
  editedCell.value.content = contentBeforeEdition
  mode.value = 'read'
}

// Enter keeps the text, Escape restores the previous one (decision 2026-12-23)
const closeWithKeyboard = async (evt, close) => {
  // Enter and Escape are also used to choose a suggestion of an input method (e.g. Japanese)
  if (evt.isComposing) return
  // without this, Enter would also click the button that gets the focus
  evt.preventDefault()
  close()
  await nextTick()
  editButton.value?.focus()
}
</script>
<template>
  <!-- play: the label makes the whole cell toggle its checkbox, once -->
  <label v-if="!editable" class="cell-component" :class="{ checked: isChecked }" :style="{ '--text-scale': textScale }">
    <span class="cell-text">{{ text }}</span>
    <input class="check-input" type="checkbox" :aria-label="checkLabel" :disabled="readonly"
      :checked="isChecked" @change="onCheck"/>
  </label>
  <div v-else class="cell-component" :class="{ checked: isChecked, editing: mode === 'edit' }"
    :style="{ '--text-scale': textScale }">
    <button v-show="mode === 'read'" ref="editButton" type="button" class="cell-button" :aria-label="editLabel"
      :disabled="readonly" @click="openEdition()">{{ text }}</button>
    <input v-show="mode === 'edit'" ref="editInput" v-model="editedCell.content" class="content-input"
      :name="'cell-content-' + position" :aria-label="t('cell.label', { position })" type="text" maxlength="1000"
      @blur="closeEdition()" @keydown.enter="closeWithKeyboard($event, closeEdition)"
      @keydown.esc="closeWithKeyboard($event, cancelEdition)"/>
  </div>
</template>

<style lang="scss">

@use "./../../variables.scss";

.cell-component {
  --focus: var(--text-on-light);
  // the longest word on one line, but not smaller than the minimum: then the word is cut on two lines
  // and the row gets taller
  --cell-font: clamp(var(--cell-font-min, 13px), calc(var(--text-scale, 0.1) * 78cqi / var(--size)), 1.5rem);
  position: relative;
  // the ink is behind the text but above the cell
  isolation: isolate;
  display: grid;
  place-items: center;
  width: 100%;
  min-width: 0;
  height: 100%;
  padding: var(--cell-padding);
  border: 2px solid var(--cell-border);
  border-radius: var(--cell-radius);
  background: var(--cell-bg);
  box-shadow: 0 3px 0 var(--cell-border);
  color: #000;
  font: 700 var(--cell-font)/1.15 var(--body-font);
  text-align: center;
  overflow-wrap: anywhere;
  hyphens: auto;
  cursor: pointer;
  transition: transform 0.08s, box-shadow 0.08s;
  // no grey flash and no zoom on a double tap: the players tap fast
  -webkit-tap-highlight-color: transparent;
  touch-action: manipulation;

  &:active:not(:has(:disabled)) {
    transform: translateY(2px);
    box-shadow: 0 1px 0 var(--cell-border);
  }

  &:has(:disabled) {
    cursor: not-allowed;
  }

  &:has(.check-input:focus-visible),
  .cell-button:focus-visible {
    outline: 3px solid var(--focus);
    outline-offset: -5px;
  }

  .cell-text {
    min-width: 0;
    max-width: 100%;
  }

  // the dabber ink: a round stamp, darker at its edge
  &::before {
    content: "";
    position: absolute;
    z-index: -1;
    inset: 4%;
    border-radius: 48% 52% 55% 45% / 53% 46% 54% 47%;
    background: radial-gradient(closest-side,
      color-mix(in srgb, var(--ink) 78%, var(--cell-bg)) 0 65%,
      color-mix(in srgb, var(--ink) 90%, var(--cell-bg)) 88%,
      var(--ink) 96%);
    transform: rotate(var(--stamp-angle, 0deg)) scale(0);
    transition: transform 0.15s;
  }

  // the tick: the state is not given by the colour only
  &::after {
    content: "✓";
    // without the sign in the name read by a screen reader: the checkbox already says it
    content: "✓" / "";
    position: absolute;
    top: -8px;
    right: -6px;
    width: 1.25rem;
    height: 1.25rem;
    border: 2px solid var(--cell-bg);
    border-radius: 50%;
    background: var(--text-on-light);
    color: var(--text-on-dark);
    font: 700 0.75rem/1rem system-ui, sans-serif;
    transform: scale(0);
  }

  &.checked::before {
    transform: rotate(var(--stamp-angle, 0deg));
    animation: stamp 0.3s ease-out;
  }

  &.checked::after {
    transform: none;
  }

  // the real checkbox covers the cell: the ink and the tick show its state
  input.check-input {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    opacity: 0;
    cursor: inherit;
  }

  .cell-button {
    width: 100%;
    min-width: 0;
    height: 100%;
    min-height: 0;
    padding: 0;
    border-radius: inherit;
    background: none;
    box-shadow: none;
    color: inherit;
    font: inherit;
    overflow-wrap: inherit;
    opacity: 1;
    transform: none;
  }
}

.cell-component input.content-input {
  width: 100%;
  min-width: 0;
  height: 100%;
  padding: 0.25rem;
  border-color: transparent;
  border-radius: inherit;
  background: #fff;
  color: #000;
  text-align: center;
}

@keyframes stamp {
  0% { transform: rotate(var(--stamp-angle, 0deg)) scale(1.6); opacity: 0; }
  55% { transform: rotate(var(--stamp-angle, 0deg)) scale(0.9); opacity: 1; }
}

// the stamps are not all the same, like by hand
.grid-cell:nth-child(3n + 1) { --stamp-angle: 175deg; }
.grid-cell:nth-child(4n + 2) { --stamp-angle: 8deg; }
.grid-cell:nth-child(5n + 3) { --stamp-angle: -7deg; }

@media (max-width: variables.$breakPointMedium) {
  // a cell of a phone is too narrow to write in: the field takes the whole row of the grid
  .cell-component.editing {
    position: static;
    // the field must be above the next cells
    isolation: auto;

    &::before, &::after {
      display: none;
    }

    input.content-input {
      position: absolute;
      right: 0;
      left: 0;
      z-index: 5;
      height: auto;
      border: 3px solid var(--text-on-light);
      border-radius: var(--radius-small);
    }
  }
}
</style>
