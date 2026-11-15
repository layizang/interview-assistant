<script setup>
const props = defineProps({
  status: { type: String, default: '' }
})

const TEXT = { DRAFT: '草稿', SUBMITTED: '评估中', EVALUATED: '已评估', FAILED: '评估失败' }
const COLOR = { DRAFT: '', SUBMITTED: 'blue', EVALUATED: 'green', FAILED: 'red' }
</script>

<template>
  <span v-if="status" class="tag" :class="COLOR[status]">{{ TEXT[status] || status }}</span>
</template>
