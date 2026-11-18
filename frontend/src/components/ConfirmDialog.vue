<script setup>
defineProps({
  open: { type: Boolean, default: false },
  title: { type: String, default: '确认操作' },
  message: { type: String, default: '' },
  confirmText: { type: String, default: '确定' },
  danger: { type: Boolean, default: false },
  loading: { type: Boolean, default: false }
})

const emit = defineEmits(['cancel', 'confirm'])
</script>

<template>
  <div v-if="open" class="modal-mask" @click.self="!loading && emit('cancel')">
    <div class="card modal modal-sm">
      <h3>{{ title }}</h3>
      <p v-if="message" class="muted">{{ message }}</p>
      <div class="modal-actions">
        <button class="btn" :disabled="loading" @click="emit('cancel')">取消</button>
        <button
          class="btn"
          :class="danger ? 'danger-solid' : 'primary'"
          :disabled="loading"
          @click="emit('confirm')"
        >
          {{ loading ? '处理中…' : confirmText }}
        </button>
      </div>
    </div>
  </div>
</template>
