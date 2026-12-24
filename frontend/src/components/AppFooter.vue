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
  padding: 20px;
  border-top: 1px solid var(--bg-highlight);
  background: var(--bg);

  nav {
    flex-wrap: wrap;
    justify-content: center;
  }
}
</style>
