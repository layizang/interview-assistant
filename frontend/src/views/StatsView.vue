<script setup>
import { computed, onMounted, ref } from 'vue'
import { getStats } from '@/api'

const stats = ref(null)
const error = ref('')
const loading = ref(true)

const DIM_NAME = { tech: '技术点覆盖', logic: '逻辑顺序', depth: '深度', expression: '表达' }
const KEYS = ['tech', 'logic', 'depth', 'expression']

const scores = computed(() => stats.value?.avgScores || {})

onMounted(async () => {
  try {
    stats.value = await getStats({ days: 30 })
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div>
    <h2>统计</h2>

    <div v-if="loading" class="loading">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>

    <template v-else-if="stats">
      <div class="cards-row">
        <div class="card stat"><b>{{ stats.answerCount }}</b><span>累计作答</span></div>
        <div class="card stat"><b>{{ stats.evaluatedCount }}</b><span>已评估</span></div>
        <div class="card stat"><b>{{ stats.streakDays }}</b><span>连续天数</span></div>
        <div class="card stat"><b>{{ DIM_NAME[stats.weakestDimension] || stats.weakestDimension || '-' }}</b><span>最弱维度</span></div>
      </div>

      <div class="card">
        <h3>维度均分</h3>
        <div v-for="k in KEYS" :key="k" class="dim">
          <div class="dim-head">
            <span>{{ DIM_NAME[k] }}</span>
            <span class="muted">{{ scores[k] != null ? Number(scores[k]).toFixed(2) : '-' }}</span>
          </div>
          <div class="bar"><i :style="{ width: Math.min(100, (Number(scores[k]) || 0) * 20) + '%' }"></i></div>
        </div>
      </div>
    </template>
  </div>
</template>
