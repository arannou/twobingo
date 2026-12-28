<script setup>
import { useI18n } from 'vue-i18n'
import StaticPage from './StaticPage.vue'

const { t } = useI18n()
</script>

<template>
  <StaticPage :title="t('staticPages.contact.title')">
    <p>{{ t('staticPages.contact.text') }}</p>
    <!-- plain text until the address is known, not a broken link -->
    <p>{{ t('staticPages.contact.address') }}</p>
  </StaticPage>
</template>
