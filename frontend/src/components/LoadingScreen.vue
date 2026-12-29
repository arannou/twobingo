<script setup>
import { useI18n } from 'vue-i18n'

// shown while the server starts (TB-26)
defineProps({
  // the server did not start in time
  failed: {
    type: Boolean,
    default: false
  }
})
defineEmits(['retry'])

const { t } = useI18n()
</script>

<template>
  <div class="loading-screen">
    <div v-if="failed" class="panel" role="alert">
      <h2 class="section-title">{{ t('loadingScreen.failedTitle') }}</h2>
      <p>{{ t('loadingScreen.failedMessage') }}</p>
      <button type="button" class="primary" @click="$emit('retry')">{{ t('loadingScreen.retry') }}</button>
    </div>
    <div v-else class="panel" role="status">
      <div class="loading-grid" aria-hidden="true">
        <span v-for="n in 9" :key="n"></span>
      </div>
      <h2 class="section-title">{{ t('loadingScreen.title') }}</h2>
      <p>{{ t('loadingScreen.message') }}</p>
    </div>
  </div>
</template>

<style lang="scss">
.loading-screen {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
  text-align: center;

  .panel {
    max-width: 28rem;
  }

  h2 {
    margin-bottom: 0.5rem;
  }

  button {
    margin-top: 1rem;
  }
}

// a small bingo grid whose cells get a stamp one after the other
.loading-grid {
  display: grid;
  grid-template-columns: repeat(3, 2.5rem);
  gap: 0.4rem;
  justify-content: center;
  margin-bottom: 1.5rem;

  span {
    height: 2.5rem;
    padding: 0.25rem;
    border: 2px solid var(--border);
    border-radius: 0.6rem;

    &::before {
      content: "";
      display: block;
      height: 100%;
      border-radius: 50%;
      background: var(--ball-2);
      animation: loading-cell 2.7s infinite backwards;
    }

    @for $i from 1 through 9 {
      &:nth-child(#{$i})::before {
        animation-delay: #{$i * 0.2}s;
      }
    }
  }
}

@keyframes loading-cell {
  0%, 60%, 100% { transform: scale(0); }
  15% { transform: scale(1.15); }
  20%, 45% { transform: scale(1); }
}
</style>
