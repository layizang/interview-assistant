<script setup>
import StatusTag from '@/components/StatusTag.vue'

defineProps({
  answer: { type: Object, required: true },
  showMeta: { type: Boolean, default: true },
  to: { type: String, default: '' },
  plain: { type: Boolean, default: false }
})
</script>

<template>
  <div class="list-item" :class="{ card: !plain }">
    <div class="card-head">
      <RouterLink class="title" :to="to || `/answers/${answer.id}`">
        {{ answer.questionTitle || ('作答 ' + answer.id) }}
      </RouterLink>
      <StatusTag :status="answer.status" />
    </div>
    <div v-if="showMeta" class="meta-row muted small">
      <span v-if="answer.wordCount != null">{{ answer.wordCount }} 字</span>
      <span v-if="answer.submitTime">{{ answer.submitTime }}</span>
      <span v-if="answer.avgScore != null">均分 {{ Number(answer.avgScore).toFixed(2) }}</span>
      <span v-if="answer.depthLevel != null">深度 {{ answer.depthLevel }}</span>
    </div>
  </div>
</template>
