<template>
  <div class="dashboard">

    <!-- Status Messages -->
    <div v-if="gridStore.error" class="banner error-message" role="alert">
      <p>{{ gridStore.error }}</p>
    </div>
    <div role="status">
      <div v-if="gridStore.infoMessage" class="banner info-message">
        <p>{{ gridStore.infoMessage }}</p>
        <button class="small" @click="gridStore.infoMessage = null">{{ t('dashboard.dismiss') }}</button>
      </div>
    </div>
    <div v-if="!userStore.currentUser.username" class="banner info-message">
      <p>{{ t('dashboard.connectToCreateGrids') }}</p>
      <p v-if="guestPseudo">{{ t('dashboard.guestGames', { pseudo: guestPseudo }) }}</p>
    </div>

    <div role="status">
      <div v-if="gridStore.loading" class="banner loading-message">
        <p>{{ t('dashboard.loading') }}</p>
      </div>
    </div>

    <!-- Controls -->
    <div v-if="userStore.currentUser.username" class="panel toolbar">
      <div class="button-group">
        <button @click="navigateToCreate" class="primary">
          <span aria-hidden="true">➕</span> {{ t('dashboard.create') }}
        </button>
        <button @click="loadGrids" :disabled="gridStore.loading">
          {{ t('dashboard.refresh') }}
        </button>
      </div>

      <!-- Filters -->
      <div class="filter-section">
        <div>
          <label>
            <input
              type="checkbox"
              v-model="gridStore.filterOwner"
            />
            {{ t('dashboard.ownerOnly') }}
          </label>
        </div>

        <div>
          <label>
            <input
              type="checkbox"
              v-model="gridStore.filterArchived"
              @change="gridStore.toggleArchivedFilter"
            />
            {{ t('dashboard.archivedItems') }}
          </label>
        </div>
      </div>
    </div>


    <!-- Items List -->
    <div v-if="gridsList.length > 0" class="grid-list">
      <GridCard
        v-for="grid in gridsList"
        :key="grid.id"
        :grid="grid"
      >
      </GridCard>
    </div>

    <div v-else class="panel balls no-items">
      <p>{{ t('dashboard.noItems') }}</p>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { useGridStore } from '../stores/grid'
import { useUserStore } from '../stores/user'
import { computed, onMounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import GridCard from './GridComponents/GridCard.vue'
import { guestSession } from '../services/guestSession'


const router = useRouter()
const gridStore = useGridStore()
const userStore = useUserStore()
const { t } = useI18n()

const navigateToCreate = () => {
  router.push('/grid-creator')
}

// anonymous player of this browser (TB-10)
const guestPseudo = ref(guestSession.getToken() ? guestSession.getPseudo() : null)

const loadGrids = async () => {
  guestPseudo.value = guestSession.getToken() ? guestSession.getPseudo() : null
  // a registered user, or an anonymous player: the API returns their grids
  if (userStore.currentUser.username || guestSession.getToken()) {
    gridStore.fetchForUser()
  } else {
    console.log('No user logged in, loading grids from localStorage')
    let lsGrids = localStorage.getItem('grids')
    if (lsGrids) {
      try {
        const parsedGrids = JSON.parse(lsGrids)
        gridStore.grids = parsedGrids
      } catch (e) {
        console.error('Failed to parse grids from localStorage:', e)
        gridStore.grids = []
      }
    } else {
      gridStore.grids = []
    }
  }
}


// the "owner only" filter is hidden without an account: it must not hide the games of a guest (TBBUG-017)
const gridsList = computed(() => {
  const username = userStore.currentUser.username
  if (!username || !gridStore.filterOwner) return gridStore.grids
  return gridStore.grids.filter((grid) => grid.creatorUsername === username)
})
// Load items on component mount
onMounted(() => {
  loadGrids()
})

// watcher on userStore.currentUser.username to reload grids when user logs in or out
watch(() => userStore.currentUser.username, (newUsername, oldUsername) => {
  loadGrids()
})


</script>

<style scoped lang="scss">
.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 0.75rem 1.5rem;
  margin-bottom: 1.5rem;

  .button-group {
    margin: 0;
  }
}

.filter-section {
  display: flex;
  flex-wrap: wrap;
  gap: 0 1.25rem;

  label {
    display: flex;
    align-items: center;
    gap: 0.5rem;
    min-height: var(--touch);
    cursor: pointer;
  }
}

.no-items {
  padding: 2.5rem 1rem;
}

.grid-list {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 21.5rem), 1fr));
  gap: 1.25rem;
}
</style>
