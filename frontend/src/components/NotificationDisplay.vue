<script setup>
import { useI18n } from 'vue-i18n'
import { useToastStore } from '../stores/toasts'

// toast popups (TB-12); the messages are already translated by the caller
const toastStore = useToastStore()
const { t } = useI18n()
</script>

<template>
  <div class="toast-container" role="status" aria-live="polite">
    <div
      v-for="toast in toastStore.toasts"
      :key="toast.id"
      class="toast"
      :class="`toast-${toast.type}`"
      :role="toast.type === 'error' ? 'alert' : undefined"
    >
      <span class="toast-message">{{ toast.message }}</span>
      <button
        class="toast-close"
        type="button"
        :aria-label="t('toast.dismiss')"
        :title="t('toast.dismiss')"
        @click="toastStore.dismiss(toast.id)"
      >✕</button>
    </div>
  </div>
</template>

<style lang="scss">
.toast-container {
  position: fixed;
  right: 1rem;
  bottom: 1rem;
  left: 1rem;
  z-index: 1000;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 0.75rem;
  pointer-events: none;
}

.toast {
  --focus: var(--text-on-dark);
  display: flex;
  align-items: center;
  gap: 0.5rem;
  max-width: 26rem;
  padding: 0.25rem 0.25rem 0.25rem 1rem;
  border: 2px solid var(--text-on-dark);
  border-radius: var(--radius-small);
  box-shadow: 0 6px 16px rgb(0 0 0 / 35%);
  color: var(--text-on-dark);
  font-weight: 700;
  text-align: left;
  overflow-wrap: anywhere;
  pointer-events: auto;
  animation: toast-in 0.25s ease-out;

  &.toast-success {
    background: var(--success);
  }

  &.toast-error {
    background: var(--failure);
  }

  .toast-close {
    flex-shrink: 0;
    min-width: var(--touch);
    padding: 0;
    background: transparent;
    box-shadow: none;
    color: inherit;
  }
}

@keyframes toast-in {
  from { opacity: 0; transform: translateY(1rem); }
}
</style>
