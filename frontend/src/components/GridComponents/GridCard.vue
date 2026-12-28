<script setup>

import { useRouter } from 'vue-router'
import { onBeforeUnmount, ref, useId, useTemplateRef, nextTick, computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useGridStore } from '../../stores/grid'
import { useUserStore } from '../../stores/user'
import { useToastStore } from '../../stores/toasts'


const router = useRouter()
const gridStore = useGridStore()
const userStore = useUserStore()
const toastStore = useToastStore()
const { t } = useI18n()

const props = defineProps({
  grid: Object
})


const isCreator = computed(() =>
  !!userStore.currentUser.username && props.grid.creatorUsername === userStore.currentUser.username
)

// a pending, kicked or banned player cannot open the grid (TBBUG-008, TB-22)
const isPending = computed(() => props.grid.participationStatus === 'PENDING')
const isKicked = computed(() => props.grid.participationStatus === 'KICKED')
const isBanned = computed(() => props.grid.participationStatus === 'BANNED')
const canPlay = computed(() => !isPending.value && !isKicked.value && !isBanned.value)

// only the creator can edit the grid (decision 2026-12-22 #2)
const canEdit = computed(() => isCreator.value && !props.grid.isArchived)

// button names that make sense out of context, e.g. in a list of buttons
const actionLabel = (action) => t(`gridCard.actions.${action}`, { name: props.grid.name })

// success and errors are shown as toasts (TB-12)
const onToggleArchive = async () => {
  const name = props.grid.name
  const archived = !props.grid.isArchived
  try {
    await gridStore.setArchived(props.grid.id, archived)
    toastStore.success(t(archived ? 'toast.gridArchived' : 'toast.gridUnarchived', { name }))
  } catch (err) {
    toastStore.error(err.message)
  }
}

// 'success', 'failure' or null; the message covers the card for 4 seconds
const copyResult = ref(null)
let copyTimer = null

const hideCopyResult = () => {
    clearTimeout(copyTimer)
    copyResult.value = null
}

const showCopyResult = (result) => {
    hideCopyResult()
    copyResult.value = result
    copyTimer = setTimeout(hideCopyResult, 4000)
}

onBeforeUnmount(() => clearTimeout(copyTimer))

const copyLink = () => {
    const link = `${window.location.origin}/join/${props.grid.shareURL}`
    navigator.clipboard.writeText(link)
        .then(() => showCopyResult('success'))
        .catch(err => {
            console.error('Failed to copy link:', err)
            showCopyResult('failure')
        })
}

const confirmationVisible = ref(false)
const deleteButton = useTemplateRef('deleteButton')
const cancelButton = useTemplateRef('cancelButton')
const confirmLabelId = useId()

const onDeleteClick = async () => {
    hideCopyResult()
    confirmationVisible.value = true
    await nextTick()
    // the safe answer gets the focus
    cancelButton.value?.focus()
}

const closeConfirmation = async () => {
    confirmationVisible.value = false
    // the card is inert until the next render
    await nextTick()
    deleteButton.value?.focus()
}

const onConfirmDelete = async () => {
  const name = props.grid.name
  try {
    await gridStore.deleteGrid(props.grid.id)
    toastStore.success(t('toast.gridDeleted', { name }))
  } catch (err) {
    closeConfirmation()
    toastStore.error(err.message)
  }
}

const onEditGrid = () => {
  gridStore.selectedGrid = props.grid
  router.push({name: 'GridEditor', query: { 'gridId': props.grid.id }})
}
const onClickPlay = () => {
  gridStore.selectedGrid = props.grid
  router.push({name: 'GridPlayer', params: { 'gridId': props.grid.id }})
}

</script>
<template>
  <div class="grid-card">
    <div v-if="confirmationVisible" class="confirmation confirm-delete" role="group"
      :aria-labelledby="confirmLabelId" @keydown.esc="closeConfirmation()">
      <p :id="confirmLabelId">{{ t('gridCard.confirmDelete') }}</p>
      <div class="button-group">
        <button class="small" :aria-label="actionLabel('confirmDelete')" @click="onConfirmDelete()">{{ t('answer.yes') }}</button>
        <button ref="cancelButton" class="small" :aria-label="actionLabel('cancelDelete')" @click="closeConfirmation()">{{ t('answer.no') }}</button>
      </div>
    </div>
    <div role="status">
      <div v-if="copyResult === 'success'" class="confirmation confirm-success">
        <p>{{ t('gridCard.copySuccess') }}</p>
      </div>
    </div>
    <div v-if="copyResult === 'failure'" class="confirmation confirm-failure" role="alert">
      <p>{{ t('gridCard.copyFailure') }}</p>
    </div>
    <!-- not reachable while the confirmation covers it -->
    <div :inert="confirmationVisible || null">
      <h2 class="section-title">{{ props.grid.name }} <span v-if="props.grid.isArchived" class="archived-badge">{{ t('gridCard.archived') }}</span>
        <span v-if="isPending" class="status-badge pending-badge">{{ t('gridCard.pending') }}</span>
        <span v-if="isKicked" class="status-badge kicked-badge">{{ t('gridCard.kicked') }}</span>
        <span v-if="isBanned" class="status-badge banned-badge">{{ t('gridCard.banned') }}</span></h2>
      <p>{{ props.grid.description }}</p>

      <div class="icon-group">
        <button v-if="canPlay" class="small primary play-button" @click="onClickPlay()"
          :title="t('verb.play')" :aria-label="actionLabel('play')"> {{t('verb.play') }} <span aria-hidden="true">⚡</span></button>
        <button class="small share-button" @click="copyLink()" :title="t('verb.share')" :aria-label="actionLabel('share')">🔗</button>
        <!-- archived grids are read-only (TBBUG-010) -->
        <button v-if="canEdit" class="small edit-button" @click="onEditGrid()" :title="t('verb.edit')" :aria-label="actionLabel('edit')">✏️</button>
        <button v-if="isCreator" ref="deleteButton" class="small" @click="onDeleteClick()" :title="t('verb.delete')" :aria-label="actionLabel('delete')">🗑️</button>
        <button v-if="isCreator" class="small" @click="onToggleArchive()"
          :title="props.grid.isArchived ? t('verb.unarchive') : t('verb.archive')"
          :aria-label="actionLabel(props.grid.isArchived ? 'unarchive' : 'archive')">
          {{ props.grid.isArchived ? t('verb.unarchive') : t('verb.archive') }}
        </button>
      </div>
      <p v-if="isPending" class="pending-message">{{ t('gridCard.pendingMessage') }}</p>
    </div>
  </div>
</template>

<style lang="scss">
.grid-card {
  border-radius: 5px;
  background-color: var(--bg-highlight);
  padding: 1rem;
  position: relative;

  .icon-group {
    margin-top: 10px;
  }

  .archived-badge, .status-badge {
    font-size: 12px;
    font-weight: normal;
    padding: 2px 6px;
    border-radius: 4px;
    background: var(--yellow);
    color: var(--text-on-light);
  }
}

@keyframes fadeConfirmation {
	0% {
		opacity: 1;
	}

	100% {
		opacity: 0;
	}
}

.confirmation {
    position: absolute;
    border-radius: 5px;
    width: 100%;
    height: 100%;
    top: 0;
    right: 0;
    padding: 1rem;
    --focus: var(--text-on-dark);
    color: var(--text-on-dark);

    &.confirm-delete {
      background: #000000b8;
    }
    &.confirm-success {
      background: var(--success);
      // animate opacity from 1 to 0 over 2 seconds, then hide
      animation: fadeConfirmation 2s ease-in-out 2s 1 normal forwards;
    }
    &.confirm-failure {
      background: var(--failure);
      animation: fadeConfirmation 2s ease-in-out 2s 1 normal forwards;
    }

}

// the message still disappears after 4 seconds, without the fade
@media (prefers-reduced-motion: reduce) {
  .confirmation.confirm-success,
  .confirmation.confirm-failure {
    animation: none;
  }
}

.confirmation .button-group {
  justify-content: center;
}
</style>