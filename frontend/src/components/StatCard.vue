<script setup>
defineProps({
  label: { type: String, required: true },
  value: { type: [String, Number], default: '-' },
  hint: { type: String, default: '' }
})
</script>

<template>
  <div class="card stat">
    <b>{{ value }}</b>
    <span>{{ label }}</span>
    <em v-if="hint">{{ hint }}</em>
  </div>
</template>
