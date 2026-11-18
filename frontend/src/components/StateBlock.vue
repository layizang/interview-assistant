<script setup>
defineProps({
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  empty: { type: Boolean, default: false },
  emptyText: { type: String, default: '暂无数据' }
})
</script>

<template>
  <div v-if="loading" class="state-block">加载中…</div>
  <p v-else-if="error" class="card error-box">{{ error }}</p>
  <div v-else-if="empty" class="card state-block">{{ emptyText }}</div>
  <slot v-else />
</template>
