<script setup>
// layout of the text pages: about, legal notice, contact (TB-17)
defineProps({
  title: {
    type: String,
    required: true
  }
})
</script>

<template>
  <article class="static-page">
    <h2>{{ title }}</h2>
    <slot />
  </article>
</template>

<style lang="scss">
.static-page {
  max-width: 45rem;
  margin: 0 auto;
  padding: 40px 20px 20px;
  text-align: left;
  overflow-wrap: break-word;

  h2 {
    font-size: 1.5rem;
    font-weight: bold;
  }

  h3 {
    margin: 1.5rem 0 0.5rem;
  }

  h4 {
    margin: 1rem 0 0.25rem;
  }

  ul {
    padding-left: 1.5rem;
  }

  li {
    margin-top: 0.5rem;
  }
}
</style>
