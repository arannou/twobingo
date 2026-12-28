<script setup>
import { computed, nextTick, ref, useId, useTemplateRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAdminStore } from '../../stores/admin'
import { useUserStore } from '../../stores/user'

// review and run the cleanup of the old grids and accounts (TB-16)

const adminStore = useAdminStore()
const userStore = useUserStore()
const { t, locale } = useI18n()

const status = computed(() => adminStore.status)
const hasCandidates = computed(() => !!status.value && status.value.grids.length + status.value.accounts.length > 0)

const formatDate = (date) =>
  new Intl.DateTimeFormat(locale.value, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(date))

const confirmationVisible = ref(false)
const title = useTemplateRef('title')
const runButton = useTemplateRef('runButton')
const cancelButton = useTemplateRef('cancelButton')
const confirmTextId = useId()

const openConfirmation = async () => {
  confirmationVisible.value = true
  await nextTick()
  // the safe answer gets the focus
  cancelButton.value?.focus()
}

const closeConfirmation = async () => {
  confirmationVisible.value = false
  await nextTick()
  runButton.value?.focus()
}

const onConfirm = () => {
  confirmationVisible.value = false
  // the run button is disabled during the cleanup: it cannot take the focus back
  title.value?.focus()
  adminStore.runCleanup()
}

// on a page reload, the user is known only after the answer of the server
watch(() => adminStore.isAdmin, (isAdmin) => {
  confirmationVisible.value = false
  if (isAdmin) adminStore.fetchCleanup()
}, { immediate: true })
</script>

<template>
  <div class="cleanup-page">
    <h2 ref="title" tabindex="-1">{{ t('cleanup.title') }}</h2>

    <template v-if="adminStore.isAdmin">
      <div v-if="adminStore.error" class="banner error-message" role="alert">
        <p>{{ adminStore.error }}</p>
      </div>
      <div role="status">
        <div v-if="adminStore.loading" class="banner loading-message">
          <p>{{ t('cleanup.loading') }}</p>
        </div>
        <div v-if="adminStore.lastResult" class="banner info-message cleanup-result">
          <p>{{ t('cleanup.finished') }}</p>
          <p>{{ t('cleanup.deleted', { grids: adminStore.lastResult.deletedGrids, accounts: adminStore.lastResult.deletedAccounts }) }}</p>
          <p v-if="adminStore.lastResult.failures" class="failures">{{ t('cleanup.failures', { count: adminStore.lastResult.failures }) }}</p>
        </div>
      </div>

      <div v-if="confirmationVisible" class="cleanup-confirmation" role="group" :aria-labelledby="confirmTextId"
        @keydown.esc="closeConfirmation()">
        <p :id="confirmTextId">{{ t('cleanup.confirm.text') }}</p>
        <div class="button-group">
          <button type="button" class="confirm-button" @click="onConfirm()">{{ t('cleanup.confirm.yes') }}</button>
          <button ref="cancelButton" type="button" class="cancel-button" @click="closeConfirmation()">{{ t('cleanup.confirm.no') }}</button>
        </div>
      </div>
      <div v-else class="button-group">
        <button type="button" class="refresh-button" :disabled="adminStore.loading" @click="adminStore.fetchCleanup()">{{ t('cleanup.refresh') }}</button>
        <button ref="runButton" type="button" class="run-button" :disabled="adminStore.loading || !hasCandidates"
          @click="openConfirmation()">{{ t('cleanup.run') }}</button>
      </div>

      <template v-if="status">
        <section class="cleanup-rules">
          <h3>{{ t('cleanup.rules.title') }}</h3>
          <ul>
            <li>{{ t('cleanup.rules.grids', { months: status.archivedGridMonths }) }}</li>
            <li>{{ t('cleanup.rules.accounts', { years: status.inactiveAccountYears }) }}</li>
            <li>{{ t(status.automatic ? 'cleanup.rules.automaticOn' : 'cleanup.rules.automaticOff') }}</li>
          </ul>
        </section>

        <section class="cleanup-last-run">
          <h3>{{ t('cleanup.lastRun.title') }}</h3>
          <template v-if="status.lastRun">
            <p>{{ t(status.lastRun.automatic ? 'cleanup.lastRun.automatic' : 'cleanup.lastRun.manual', { date: formatDate(status.lastRun.runAt) }) }}</p>
            <p>{{ t('cleanup.deleted', { grids: status.lastRun.deletedGrids, accounts: status.lastRun.deletedAccounts }) }}</p>
            <p v-if="status.lastRun.failures" class="failures">{{ t('cleanup.failures', { count: status.lastRun.failures }) }}</p>
          </template>
          <p v-else>{{ t('cleanup.lastRun.never') }}</p>
        </section>

        <section class="cleanup-candidates">
          <h3>{{ t('cleanup.candidates.title') }}</h3>

          <table v-if="status.grids.length" class="grid-candidates">
            <caption>{{ t('cleanup.candidates.grids') }}</caption>
            <thead>
              <tr>
                <th scope="col">{{ t('cleanup.candidates.gridName') }}</th>
                <th scope="col">{{ t('cleanup.candidates.creator') }}</th>
                <th scope="col">{{ t('cleanup.candidates.lastActivity') }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="grid in status.grids" :key="grid.id">
                <th scope="row">{{ grid.name }}</th>
                <td>{{ grid.creatorUsername || t('cleanup.candidates.noCreator') }}</td>
                <td>{{ formatDate(grid.lastActivityAt) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="no-candidates">{{ t('cleanup.candidates.noGrids') }}</p>

          <table v-if="status.accounts.length" class="account-candidates">
            <caption>{{ t('cleanup.candidates.accounts') }}</caption>
            <thead>
              <tr>
                <th scope="col">{{ t('cleanup.candidates.username') }}</th>
                <th scope="col">{{ t('cleanup.candidates.gridCount') }}</th>
                <th scope="col">{{ t('cleanup.candidates.lastActivity') }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="account in status.accounts" :key="account.id">
                <th scope="row">{{ account.username }}</th>
                <td>{{ account.gridCount }}</td>
                <td>{{ formatDate(account.lastActivityAt) }}</td>
              </tr>
            </tbody>
          </table>
          <p v-else class="no-candidates">{{ t('cleanup.candidates.noAccounts') }}</p>
        </section>
      </template>
    </template>

    <div v-else role="status">
      <p v-if="userStore.loading">{{ t('cleanup.loading') }}</p>
      <p v-else class="admin-only">{{ t('cleanup.adminOnly') }}</p>
    </div>
  </div>
</template>

<style scoped lang="scss">
.cleanup-page {
  max-width: 45rem;
  margin: 0 auto;
  padding: 40px 20px 20px;
  text-align: left;
  overflow-wrap: anywhere;
}

h2 {
  font-size: 1.5rem;
  font-weight: bold;
}

h3 {
  margin: 1.5rem 0 0.5rem;
}

ul {
  padding-left: 1.5rem;
}

.button-group {
  margin: 20px 0;
}

.cleanup-confirmation {
  margin: 20px 0;
  padding: 1rem;
  border: 2px solid var(--failure);
  border-radius: 4px;

  .button-group {
    margin-bottom: 0;
  }
}

.confirm-button {
  background-color: var(--failure);
}

table {
  width: 100%;
  margin-bottom: 1.5rem;
  border-collapse: collapse;
}

caption {
  margin-bottom: 0.5rem;
  font-weight: bold;
  text-align: left;
}

th,
td {
  padding: 8px;
  border-bottom: 1px solid var(--bg-highlight);
  text-align: left;
}

tbody th {
  font-weight: normal;
}
</style>
