<script setup>

import { useRouter } from 'vue-router'
import { onMounted, ref, useTemplateRef, nextTick, computed } from 'vue'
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

const copyLink = () => {
    const link = `${window.location.origin}/join/${props.grid.shareURL}`
    navigator.clipboard.writeText(link)
        .then(() => {
            copySuccessVisible.value = true
            setTimeout(() => {
                copySuccessVisible.value = false
            }, 4000)
        })
        .catch(err => {
            console.error('Failed to copy link:', err)
            copyFailureVisible.value = true
            setTimeout(() => {
                copyFailureVisible.value = false
            }, 4000)
        })
}

const confirmationVisible = ref(false)
const copySuccessVisible = ref(false)
const copyFailureVisible = ref(false)

const onDeleteClick = () => {
    confirmationVisible.value = true
}

const onConfirmDelete = async () => {
  const name = props.grid.name
  try {
    await gridStore.deleteGrid(props.grid.id)
    toastStore.success(t('toast.gridDeleted', { name }))
  } catch (err) {
    confirmationVisible.value = false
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
    <div class="confirmation confirm-delete" v-if="confirmationVisible">
      <p>{{ t('gridCard.confirmDelete') }}</p>
      <div class="button-group">
        <button class="small" @click="onConfirmDelete()">{{ t('answer.yes') }}</button>
        <button class="small" @click="confirmationVisible = false">{{ t('answer.no') }}</button>
      </div>
    </div>
    <div class="confirmation confirm-success" v-if="copySuccessVisible">
      <p>{{ t('gridCard.copySuccess') }}</p>
    </div>
      <div class="confirmation confirm-failure" v-if="copyFailureVisible">
      <p>{{ t('gridCard.copyFailure') }}</p>
    </div>
    <h3>{{ props.grid.name }} <span v-if="props.grid.isArchived" class="archived-badge">{{ t('gridCard.archived') }}</span>
      <span v-if="isPending" class="status-badge pending-badge">{{ t('gridCard.pending') }}</span>
      <span v-if="isKicked" class="status-badge kicked-badge">{{ t('gridCard.kicked') }}</span>
      <span v-if="isBanned" class="status-badge banned-badge">{{ t('gridCard.banned') }}</span></h3>
    <p>{{ props.grid.description }}</p>

    <div class="icon-group">
        <button v-if="canPlay" class="small primary play-button" @click="onClickPlay()" :title="t('verb.play')"> {{t('verb.play') }} ⚡</button>
        <button class="small" @click="copyLink()" :title="t('verb.share')">🔗</button>
        <!-- archived grids are read-only (TBBUG-010) -->
        <button v-if="canEdit" class="small edit-button" @click="onEditGrid()" :title="t('verb.edit')">✏️</button>
        <button v-if="isCreator" class="small" @click="onDeleteClick()" :title="t('verb.delete')">🗑️</button>
        <button v-if="isCreator" class="small" @click="onToggleArchive()"
          :title="props.grid.isArchived ? t('verb.unarchive') : t('verb.archive')">
          {{ props.grid.isArchived ? t('verb.unarchive') : t('verb.archive') }}
        </button>
    </div>
    <p v-if="isPending" class="pending-message">{{ t('gridCard.pendingMessage') }}</p>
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
    color: var(--text-h);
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

    &.confirm-delete {
      background: #000000b8;

      p {
        color: white;
      }
    }
    &.confirm-success {
      background: #39ba39;
      // animate opacity from 1 to 0 over 2 seconds, then hide
      animation: fadeConfirmation 2s ease-in-out 2s 1 normal forwards;
    }
    &.confirm-failure {
      background: #d53333;
      animation: fadeConfirmation 2s ease-in-out 2s 1 normal forwards;
    }

}

.confirmation .button-group {
  justify-content: center;
}
</style>