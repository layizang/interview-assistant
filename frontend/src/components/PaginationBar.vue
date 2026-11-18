<script setup>
import { computed } from 'vue'

const props = defineProps({
  page: { type: Number, default: 1 },
  size: { type: Number, default: 10 },
  total: { type: Number, default: 0 }
})

const emit = defineEmits(['change'])

const pages = computed(() => Math.max(1, Math.ceil(props.total / props.size)))
</script>

<template>
  <div class="pager">
    <button class="btn" :disabled="page <= 1" @click="emit('change', page - 1)">上一页</button>
    <span class="muted small">{{ page }} / {{ pages }}（共 {{ total }} 条）</span>
    <button class="btn" :disabled="page >= pages" @click="emit('change', page + 1)">下一页</button>
  </div>
</template>
