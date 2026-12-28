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
  <label v-if="!editable" class="cell-component" :class="{ checked: isChecked }">
    <span>{{ text }}</span>
    <input class="check-input" type="checkbox" :aria-label="checkLabel" :disabled="readonly"
      :checked="isChecked" @change="onCheck"/>
  </label>
  <div v-else class="cell-component" :class="{ checked: isChecked }">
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
  width: 20%;
  height: 20%;
  padding: .5rem;
  text-align: center;
  border: 1px solid var(--text);
  position: relative;
  display: block;

  // inside the cell, on its light background
  &:has(.check-input:focus-visible),
  .cell-button:focus-visible {
    outline: 3px solid var(--focus);
    outline-offset: -4px;
  }

  .cell-button {
    position: absolute;
    inset: 0;
    display: flex;
    justify-content: center;
    align-items: flex-start;
    padding: .5rem;
    border-radius: inherit;
    background: none;
    color: inherit;
    font: inherit;
    letter-spacing: inherit;
    word-break: inherit;
  }

  input.check-input {
    outline: none;
    position: absolute;
    top: 0;
    right: 0;
    width: 1.5rem;
    height: 1.5rem;
  }
}

.cell-component input.content-input {
  width: 100%;
  height: 100%;
  padding: .5rem;
  text-align: center;
}

.theme-round .cell-component {
  border-radius: 50%;
}

.size-3 .cell-component {
  width: 22vh;
  height: 22vh;
}

.size-4 .cell-component {
  width: 17vh;
  height: 17vh;
}

.size-5 .cell-component {
  width: 14vh;
  height: 14vh;
}

@media (max-width: variables.$breakPointSmall) {
  .size-3 .cell-component {
    width: 30vw;
    height: 30vw;
  }

  .size-4 .cell-component {
    width: 22vw;
    height: 22vw;
  }

  .size-5 .cell-component {
    width: 18vw;
    height: 18vw;
  }
}
</style>