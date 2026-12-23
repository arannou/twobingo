<script setup>
import { computed, nextTick, ref, useId, useTemplateRef, watch, onMounted, onBeforeUnmount } from 'vue'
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

// TB-22: the creator can kick (remove) an approved participant only in APPROVAL mode: in OPEN mode the
// player could join again at once. The creator can ban a participant in both modes. Never themselves.
const canKick = (participant) => props.isCreator && props.joinMode === 'APPROVAL' && !participant.creator
const canBan = (participant) => props.isCreator && !participant.creator

const storeActions = {
  approve: (participationId) => gridStore.approveParticipation(props.gridId, participationId),
  reject: (participationId) => gridStore.rejectParticipation(props.gridId, participationId),
  kick: (participationId) => gridStore.kickParticipation(props.gridId, participationId),
  ban: (participationId) => gridStore.banParticipation(props.gridId, participationId),
}

const panel = useTemplateRef('panel')
const heading = useTemplateRef('heading')
const confirmLabelId = useId()

const focusAction = (participationId, action) => {
  const button = panel.value?.querySelector(`#participant-${participationId}-${action}`)
  button?.focus()
  return !!button
}

const moderate = async (participationId, action) => {
  error.value = null
  busyId.value = participationId
  try {
    await storeActions[action](participationId)
  } catch (err) {
    error.value = err.message
  } finally {
    busyId.value = null
  }
  // the used button was removed or disabled: do not lose the keyboard position
  await nextTick()
  if (document.activeElement === document.body && !(error.value && focusAction(participationId, action))) {
    heading.value?.focus()
  }
}

// the kick or ban that waits for the confirmation of the creator: { id, action } or null
const confirmation = ref(null)

const isConfirming = (participant) => confirmation.value !== null && confirmation.value.id === participant.id

const askConfirmation = async (participant, action) => {
  confirmation.value = { id: participant.id, action }
  await nextTick()
  // the safe answer gets the focus
  panel.value?.querySelector('.confirm-no')?.focus()
}

const cancelConfirmation = async () => {
  const { id, action } = confirmation.value
  confirmation.value = null
  await nextTick()
  focusAction(id, action)
}

const confirm = async () => {
  const { id, action } = confirmation.value
  confirmation.value = null
  await moderate(id, action)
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
  <div ref="panel" class="grid-participants">
    <h3 ref="heading" tabindex="-1">{{ t('gridPlayer.participants') }}</h3>
    <button class="small" @click="load()" :title="t('dashboard.refresh')">{{ t('dashboard.refresh') }}</button>

    <div v-if="error" class="banner error-message" role="alert">{{ error }}</div>

    <ul v-if="approved.length > 0" class="participant-list">
      <li v-for="participant in approved" :key="participant.id">
        <span class="participant-color" aria-hidden="true" :style="{ backgroundColor: participant.color || 'var(--text)' }"></span>
        <span class="participant-pseudo">{{ participant.pseudo }}</span>
        <span v-if="participant.creator" class="participant-creator">({{ t('gridPlayer.creator') }})</span>
        <template v-if="!isConfirming(participant)">
          <button v-if="canKick(participant)" class="small kick-button"
            :id="`participant-${participant.id}-kick`" :aria-label="t('gridPlayer.actions.kick', { pseudo: participant.pseudo })"
            :disabled="busyId === participant.id" @click="askConfirmation(participant, 'kick')">{{ t('verb.kick') }}</button>
          <button v-if="canBan(participant)" class="small ban-button"
            :id="`participant-${participant.id}-ban`" :aria-label="t('gridPlayer.actions.ban', { pseudo: participant.pseudo })"
            :disabled="busyId === participant.id" @click="askConfirmation(participant, 'ban')">{{ t('verb.ban') }}</button>
        </template>
        <span v-else :class="['confirm', 'confirm-' + confirmation.action]" role="group"
          :aria-labelledby="confirmLabelId" @keydown.esc="cancelConfirmation()">
          <span :id="confirmLabelId">{{ t(`gridPlayer.${confirmation.action}Confirm`, { pseudo: participant.pseudo }) }}</span>
          <button class="small confirm-yes" @click="confirm()">{{ t('answer.yes') }}</button>
          <button class="small confirm-no" @click="cancelConfirmation()">{{ t('answer.no') }}</button>
        </span>
      </li>
    </ul>
    <p v-else>{{ t('gridPlayer.noParticipants') }}</p>

    <div v-if="showPending" class="pending-participants">
      <h4>{{ t('gridPlayer.pendingParticipants') }}</h4>
      <ul v-if="pending.length > 0" class="participant-list">
        <li v-for="participant in pending" :key="participant.id">
          <span class="participant-color" aria-hidden="true" :style="{ backgroundColor: participant.color || 'var(--text)' }"></span>
          <span class="participant-pseudo">{{ participant.pseudo }}</span>
          <button class="small primary" :id="`participant-${participant.id}-approve`"
            :aria-label="t('gridPlayer.actions.approve', { pseudo: participant.pseudo })"
            :disabled="busyId === participant.id" @click="moderate(participant.id, 'approve')">{{ t('verb.approve') }}</button>
          <button class="small" :id="`participant-${participant.id}-reject`"
            :aria-label="t('gridPlayer.actions.reject', { pseudo: participant.pseudo })"
            :disabled="busyId === participant.id" @click="moderate(participant.id, 'reject')">{{ t('verb.reject') }}</button>
          <button v-if="canBan(participant) && !isConfirming(participant)" class="small ban-button"
            :id="`participant-${participant.id}-ban`" :aria-label="t('gridPlayer.actions.ban', { pseudo: participant.pseudo })"
            :disabled="busyId === participant.id" @click="askConfirmation(participant, 'ban')">{{ t('verb.ban') }}</button>
          <span v-if="isConfirming(participant)" class="confirm confirm-ban" role="group"
            :aria-labelledby="confirmLabelId" @keydown.esc="cancelConfirmation()">
            <span :id="confirmLabelId">{{ t('gridPlayer.banConfirm', { pseudo: participant.pseudo }) }}</span>
            <button class="small confirm-yes" @click="confirm()">{{ t('answer.yes') }}</button>
            <button class="small confirm-no" @click="cancelConfirmation()">{{ t('answer.no') }}</button>
          </span>
        </li>
      </ul>
      <p v-else>{{ t('gridPlayer.noPendingParticipants') }}</p>
    </div>
  </div>
</template>

<style lang="scss">
.grid-participants {
  padding: 1rem;

  // same sizes as before the heading levels were fixed
  h3 {
    font-size: 1em;
  }

  h4 {
    font-size: .83em;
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

  .confirm button {
    margin-left: .5em;
  }

  .participant-creator {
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
