<script setup>
import { useI18n } from 'vue-i18n'
import StaticPage from './StaticPage.vue'

const { t } = useI18n()

// each text describes what the code does: update it when the saved data changes
const dataTopics = ['account', 'session', 'games', 'visibility', 'browser', 'security', 'deletion']
</script>

<template>
  <StaticPage :title="t('staticPages.legal.title')">
    <section>
      <h3>{{ t('staticPages.legal.publisher.title') }}</h3>
      <p>{{ t('staticPages.legal.publisher.text') }}</p>
    </section>
    <section>
      <h3>{{ t('staticPages.legal.hosting.title') }}</h3>
      <p>{{ t('staticPages.legal.hosting.text') }}</p>
    </section>
    <section>
      <h3>{{ t('staticPages.legal.data.title') }}</h3>
      <p>{{ t('staticPages.legal.data.intro') }}</p>
      <template v-for="topic in dataTopics" :key="topic">
        <h4>{{ t(`staticPages.legal.data.${topic}.title`) }}</h4>
        <p>{{ t(`staticPages.legal.data.${topic}.text`) }}</p>
      </template>
    </section>
  </StaticPage>
</template>
