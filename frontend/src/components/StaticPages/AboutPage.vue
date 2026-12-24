<script setup>
import { useI18n } from 'vue-i18n'
import StaticPage from './StaticPage.vue'

const { t } = useI18n()

const examples = ['match', 'trip']
const steps = ['create', 'join', 'check', 'win', 'archive']
</script>

<template>
  <StaticPage :title="t('staticPages.about.title')">
    <section>
      <h3>{{ t('staticPages.about.concept.title') }}</h3>
      <p>{{ t('staticPages.about.concept.text') }}</p>
      <p>{{ t('staticPages.about.concept.examples') }}</p>
      <ul>
        <li v-for="example in examples" :key="example">{{ t(`staticPages.about.concept.${example}`) }}</li>
      </ul>
    </section>
    <section>
      <h3>{{ t('staticPages.about.play.title') }}</h3>
      <ul>
        <li v-for="step in steps" :key="step">{{ t(`staticPages.about.play.${step}`) }}</li>
      </ul>
    </section>
  </StaticPage>
</template>
