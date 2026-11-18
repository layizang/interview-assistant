<script setup>
defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' }
})
</script>

<template>
  <div class="page-header">
    <div class="page-heading">
      <h2>{{ title }}</h2>
      <p v-if="subtitle" class="muted small">{{ subtitle }}</p>
    </div>
    <div class="page-actions">
      <slot />
    </div>
  </div>
</template>
