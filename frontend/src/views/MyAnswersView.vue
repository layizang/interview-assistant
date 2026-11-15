<script setup>
import { onMounted, ref } from 'vue'
import { myAnswers } from '@/api'
import StatusTag from '@/components/StatusTag.vue'

const list = ref([])
const loading = ref(true)
const error = ref('')

onMounted(async () => {
  try {
    const res = await myAnswers({ page: 1, size: 30 })
    list.value = res.list || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div>
    <h2>我的作答</h2>

    <div v-if="loading" class="loading">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>
    <div v-else-if="!list.length" class="card empty">还没有作答记录</div>

    <div v-for="a in list" :key="a.id" class="card">
      <div class="row">
        <RouterLink class="title" :to="`/answers/${a.id}`">{{ a.questionTitle || ('作答 ' + a.id) }}</RouterLink>
        <StatusTag :status="a.status" />
      </div>
      <div class="row sub muted">
        <span>{{ a.wordCount }} 字</span>
        <span>{{ a.submitTime || '' }}</span>
        <span v-if="a.avgScore != null">均分 {{ Number(a.avgScore).toFixed(2) }}</span>
        <span v-if="a.depthLevel != null">深度 {{ a.depthLevel }}</span>
      </div>
    </div>
  </div>
</template>
