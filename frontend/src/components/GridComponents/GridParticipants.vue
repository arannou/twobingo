<script setup>
import { computed, ref, watch, onMounted, onBeforeUnmount } from 'vue'
import { useI18n } from 'vue-i18n'
import { useGridStore } from '../../stores/grid'
import { useNotificationStore } from '../../stores/notifications'

const props = defineProps({
  gridId: [Number, String],
  isCreator: {
    type: Boolean,
    default: false
  },
  joinMode: {
    type: String,
    default: 'OPEN'
  }
})

const gridStore = useGridStore()
const notificationStore = useNotificationStore()
const { t } = useI18n()

const error = ref(null)
const busyId = ref(null)

const approved = computed(() => gridStore.participations.approved)
const pending = computed(() => gridStore.participations.pending)
// pending requests only exist in APPROVAL mode and are only returned to the creator
const showPending = computed(() => props.isCreator && (props.joinMode === 'APPROVAL' || pending.value.length > 0))

const load = async () => {
  if (!props.gridId) return
  error.value = null
  try {
    await gridStore.fetchParticipations(props.gridId)
  } catch (err) {
    error.value = err.message
  }
}

// the creator can kick every approved participant except themselves (TB-22)
const canKick = (participant) => props.isCreator && !participant.creator

const moderate = async (participationId, action) => {
  error.value = null
  busyId.value = participationId
  try {
    if (action === 'approve') {
      await gridStore.approveParticipation(props.gridId, participationId)
    } else if (action === 'kick') {
      await gridStore.kickParticipation(props.gridId, participationId)
    } else {
      await gridStore.rejectParticipation(props.gridId, participationId)
    }
  } catch (err) {
    error.value = err.message
  } finally {
    busyId.value = null
  }
}

// id of the participant whose removal waits for the confirmation of the creator
const confirmKickId = ref(null)

const confirmKick = async () => {
  const participationId = confirmKickId.value
  confirmKickId.value = null
  await moderate(participationId, 'kick')
}

watch(() => props.gridId, load, { immediate: true })

// real-time refresh (TB-09): 'grid:updated' for this grid, and resync after a reconnection
const onGridUpdated = (event) => {
  if (event && String(event.gridId) === String(props.gridId)) {
    load()
  }
}

onMounted(() => {
  notificationStore.onEvent('grid:updated', onGridUpdated)
  notificationStore.onEvent('connect', load)
})

onBeforeUnmount(() => {
  notificationStore.offEvent('grid:updated', onGridUpdated)
  notificationStore.offEvent('connect', load)
})
</script>

<template>
  <div class="grid-participants">
    <h4>{{ t('gridPlayer.participants') }}</h4>
    <button class="small" @click="load()" :title="t('dashboard.refresh')">{{ t('dashboard.refresh') }}</button>

    <div v-if="error" class="banner error-message">{{ error }}</div>

    <ul v-if="approved.length > 0" class="participant-list">
      <li v-for="participant in approved" :key="participant.id">
        <span class="participant-color" :style="{ backgroundColor: participant.color || 'var(--text)' }"></span>
        <span class="participant-pseudo">{{ participant.pseudo }}</span>
        <span v-if="participant.creator" class="participant-creator">({{ t('gridPlayer.creator') }})</span>
        <button v-if="canKick(participant) && confirmKickId !== participant.id" class="small kick-button"
          :disabled="busyId === participant.id" @click="confirmKickId = participant.id">{{ t('verb.kick') }}</button>
        <span v-if="confirmKickId === participant.id" class="confirm-kick">
          {{ t('gridPlayer.kickConfirm', { pseudo: participant.pseudo }) }}
          <button class="small confirm-kick-yes" @click="confirmKick()">{{ t('answer.yes') }}</button>
          <button class="small confirm-kick-no" @click="confirmKickId = null">{{ t('answer.no') }}</button>
        </span>
      </li>
    </ul>
    <p v-else>{{ t('gridPlayer.noParticipants') }}</p>

    <div v-if="showPending" class="pending-participants">
      <h5>{{ t('gridPlayer.pendingParticipants') }}</h5>
      <ul v-if="pending.length > 0" class="participant-list">
        <li v-for="participant in pending" :key="participant.id">
          <span class="participant-color" :style="{ backgroundColor: participant.color || 'var(--text)' }"></span>
          <span class="participant-pseudo">{{ participant.pseudo }}</span>
          <button class="small primary" :disabled="busyId === participant.id"
            @click="moderate(participant.id, 'approve')">{{ t('verb.approve') }}</button>
          <button class="small" :disabled="busyId === participant.id"
            @click="moderate(participant.id, 'reject')">{{ t('verb.reject') }}</button>
        </li>
      </ul>
      <p v-else>{{ t('gridPlayer.noPendingParticipants') }}</p>
    </div>
  </div>
</template>

<style lang="scss">
.grid-participants {
  padding: 1rem;

  h5 {
    margin-top: 1rem;
  }

  .participant-list {
    list-style: none;
    margin-top: .5rem;

    li {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: .5rem;
      padding: .25rem 0;
    }
  }

  .participant-creator {
    opacity: .7;
    font-size: .9em;
  }

  .participant-color {
    display: inline-block;
    width: 1rem;
    height: 1rem;
    border-radius: 50%;
    flex-shrink: 0;
  }
}
</style>
