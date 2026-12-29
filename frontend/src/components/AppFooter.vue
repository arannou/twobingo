<script setup>
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
</script>

<template>
  <footer class="app-footer">
    <nav :aria-label="t('staticPages.footer.label')">
      <RouterLink to="/about">{{ t('staticPages.footer.about') }}</RouterLink>
      <RouterLink to="/legal">{{ t('staticPages.footer.legal') }}</RouterLink>
      <RouterLink to="/contact">{{ t('staticPages.footer.contact') }}</RouterLink>
    </nav>
  </footer>
</template>

<style scoped lang="scss">
.app-footer {
  --focus: var(--page-text);
  padding: 0.25rem 1rem 0.75rem;

  nav {
    flex-wrap: wrap;
    justify-content: center;
    gap: 0 1.25rem;
  }

  a {
    display: flex;
    align-items: center;
    min-width: var(--touch);
    min-height: var(--touch);
    justify-content: center;
    color: var(--page-text);
  }
}
</style>
