<script setup>
import { computed } from 'vue'
import StatusTag from '@/components/StatusTag.vue'

const props = defineProps({
  question: { type: Object, required: true }
})

defineEmits(['favorite', 'edit', 'remove'])

const statusClass = computed(() => `st-${(props.question.myAnswerStatus || 'none').toLowerCase()}`)
</script>

<template>
  <article class="card list-item q-card" :class="statusClass">
    <div class="card-head">
      <RouterLink class="title" :to="`/questions/${question.id}`">{{ question.title }}</RouterLink>
      <StatusTag :status="question.myAnswerStatus" />
    </div>

    <div class="meta-row">
      <span class="tag cat">{{ question.category || '未分类' }}</span>
      <span class="tag" :class="'diff-' + question.difficulty">难度 {{ question.difficulty }}</span>
      <span v-if="question.source" class="muted small">{{ question.source }}</span>
      <span class="muted small">作答 {{ question.answerCount }}</span>
      <span class="spacer"></span>
      <div class="card-actions">
        <button class="btn-mini" @click="$emit('favorite', question)">
          {{ question.favorited ? '★ 已收藏' : '☆ 收藏' }}
        </button>
        <button class="btn-mini" @click="$emit('edit', question)">编辑</button>
        <button class="btn-mini danger" @click="$emit('remove', question)">删除</button>
      </div>
    </div>

    <div v-if="question.tags && question.tags.length" class="chips">
      <span v-for="t in question.tags" :key="t.id" class="chip">{{ t.name }}</span>
    </div>
  </article>
</template>
