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
  right: 16px;
  bottom: 16px;
  left: 16px;
  z-index: 1000;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  pointer-events: none;
}

.toast {
  display: flex;
  align-items: center;
  gap: 12px;
  max-width: 400px;
  padding: 12px 16px;
  border-radius: 5px;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.2);
  --focus: var(--text-on-dark);
  color: var(--text-on-dark);
  text-align: left;
  pointer-events: auto;

  &.toast-success {
    background: var(--success);
  }

  &.toast-error {
    background: var(--failure);
  }

  .toast-close {
    flex-shrink: 0;
    padding: 2px 6px;
    border: none;
    background: transparent;
    color: inherit;
    cursor: pointer;
  }
}
</style>
