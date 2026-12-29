<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { useGridStore } from '../../stores/grid'
import { useUserStore } from '../../stores/user'
import { useNotificationStore } from '../../stores/notifications'
import { guestSession } from '../../services/guestSession'

const props = defineProps({
  shareURL: String
})

const router = useRouter()
const gridStore = useGridStore()
const userStore = useUserStore()
const notificationStore = useNotificationStore()
const { t } = useI18n()

const pseudo = ref('')
const status = ref(null)
const error = ref(null)
const joining = ref(false)

const isLoggedIn = computed(() => !!userStore.currentUser.username)

// keep the invitation in memory while the user logs in or registers (see participation.md)
sessionStorage.setItem('twobingo:pendingShareURL', props.shareURL)

// suggested pseudo: the username, or the last pseudo of the anonymous player. It can be changed.
watch(() => userStore.currentUser.username, (username) => {
  if (!pseudo.value) pseudo.value = username || guestSession.getPseudo() || ''
}, { immediate: true })

const join = async () => {
  error.value = null
  joining.value = true
  try {
    const participation = await gridStore.joinGrid(props.shareURL, pseudo.value)
    if (participation.guestToken) {
      // anonymous player (TB-10): this token gives access to the game from this browser
      guestSession.save(participation.guestToken, participation.pseudo)
      notificationStore.reconnect()
    }
    status.value = participation.status
    if (participation.status === 'APPROVED') {
      sessionStorage.removeItem('twobingo:pendingShareURL')
      router.push({ name: 'GridPlayer', params: { gridId: participation.gridId } })
    }
  } catch (err) {
    error.value = err.message
  } finally {
    joining.value = false
  }
}
</script>

<template>
  <div class="panel panel-narrow balls join-grid">
    <h2 class="section-title">{{ t('joinGrid.title') }}</h2>

    <div role="status">
      <div v-if="status === 'PENDING'" class="banner info-message">
        <p>{{ t('joinGrid.pending') }}</p>
      </div>
    </div>

    <div v-if="status !== 'PENDING'">
      <label for="join-pseudo">{{ t('joinGrid.pseudo') }}</label>
      <input id="join-pseudo" name="join-pseudo" type="text" v-model="pseudo" maxlength="100" autocomplete="off" />
      <div class="button-group">
        <button class="primary" :disabled="joining || !pseudo.trim()" @click="join()">
          {{ isLoggedIn ? t('joinGrid.join') : t('joinGrid.joinAsGuest') }}
        </button>
      </div>

      <div v-if="!isLoggedIn" class="account-choice">
        <p>{{ t('joinGrid.orUseAccount') }}</p>
        <div class="button-group">
          <button @click="router.push('/login')">{{ t('userThumbnail.login') }}</button>
          <button @click="router.push('/register')">{{ t('userThumbnail.register') }}</button>
        </div>
      </div>
    </div>

    <div v-if="error" class="banner error-message" role="alert">{{ error }}</div>
  </div>
</template>

<style lang="scss">
.join-grid {
  label {
    display: block;
    margin: 1rem 0 0.25rem;
    font-weight: 700;
  }

  input {
    width: 100%;
  }

  .banner {
    margin: 1rem 0 0;
  }

  .button-group {
    justify-content: center;
    margin: 1rem 0 0;
  }

  .account-choice {
    margin-top: 1.25rem;
    padding-top: 1.25rem;
    border-top: 2px dotted var(--border);
  }
}
</style>
