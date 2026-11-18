<script setup>
import { computed } from 'vue'

const props = defineProps({
  name: { type: String, required: true },
  value: { type: Number, default: 0 },
  display: { type: String, default: '' },
  comment: { type: String, default: '' },
  max: { type: Number, default: 5 }
})

const percent = computed(() => {
  const v = Number(props.value) || 0
  return Math.min(100, (v / props.max) * 100)
})
</script>

<template>
  <div class="dim">
    <div class="dim-head">
      <span>{{ name }}</span>
      <span class="muted">{{ display || value }}</span>
    </div>
    <div class="bar"><i :style="{ width: percent + '%' }"></i></div>
    <p v-if="comment" class="small muted dim-comment">{{ comment }}</p>
  </div>
</template>
