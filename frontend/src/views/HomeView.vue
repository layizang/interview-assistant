<script setup>
import { computed, onMounted, ref } from 'vue'
import { getStats, myAnswers } from '@/api'
import { dimName } from '@/constants/dimensions'
import { auth } from '@/stores/auth'
import StatCard from '@/components/StatCard.vue'
import AnswerCard from '@/components/AnswerCard.vue'

const stats = ref(null)
const recent = ref([])
const loading = ref(true)
const error = ref('')

const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '凌晨了'
  if (h < 12) return '早上好'
  if (h < 18) return '下午好'
  return '晚上好'
})

const weakest = computed(() => {
  const d = stats.value?.weakestDimension
  return d ? dimName(d) : null
})

const todayCount = computed(() => {
  const list = stats.value?.dailyCounts || []
  const today = new Date().toISOString().slice(0, 10)
  const hit = list.find(i => i.date === today)
  return hit ? hit.count : 0
})

onMounted(async () => {
  // 两个接口互不依赖，一个挂了不该让整页白屏
  const [s, a] = await Promise.allSettled([
    getStats({ days: 30 }),
    myAnswers({ page: 1, size: 5 })
  ])
  if (s.status === 'fulfilled') stats.value = s.value
  else error.value = s.reason?.message || '统计数据加载失败'
  if (a.status === 'fulfilled') recent.value = a.value.list || []
  loading.value = false
})
</script>

<template>
  <div>
    <div class="hero card">
      <div>
        <h2>{{ greeting }}，{{ auth.nickname || '同学' }}</h2>
        <p class="muted">
          {{ todayCount > 0 ? `今天已经答了 ${todayCount} 题，保持住。` : '今天还没有作答，从一道题开始。' }}
        </p>
      </div>
      <div class="hero-actions desktop-only">
        <RouterLink class="btn primary" to="/questions">去题库</RouterLink>
        <RouterLink class="btn" to="/stats">看统计</RouterLink>
      </div>
      <RouterLink class="btn primary mobile-only hero-cta" to="/questions">继续作答</RouterLink>
    </div>

    <div v-if="loading" class="state-block">加载中…</div>

    <template v-else>
      <div class="cards-row">
        <StatCard label="累计作答" :value="stats?.answerCount ?? '-'" />
        <StatCard label="已评估" :value="stats?.evaluatedCount ?? '-'" />
        <StatCard label="连续天数" :value="stats?.streakDays ?? '-'" />
        <StatCard label="最弱维度" :value="weakest || '-'" />
      </div>

      <p v-if="error" class="card error-box">{{ error }}</p>

      <div class="grid-2">
        <div class="card">
          <div class="card-head">
            <h3 class="grow">最近作答</h3>
            <RouterLink class="muted small" to="/answers">全部 →</RouterLink>
          </div>
          <div v-if="!recent.length" class="state-block">还没有作答记录</div>
          <div v-else class="list">
            <AnswerCard v-for="a in recent" :key="a.id" :answer="a" plain :show-meta="false" />
          </div>
        </div>

        <div class="card" :class="{ highlight: weakest }">
          <h3>今日建议</h3>
          <template v-if="weakest">
            <p>你近 30 天最弱的是 <b>{{ weakest }}</b>。</p>
            <p class="muted small">下一题优先选这个维度的题，答完先自己找差距，再看 AI 的对比。</p>
          </template>
          <p v-else class="muted">累积 5 份以上评估后，这里会给出你的薄弱维度。</p>
          <RouterLink class="btn primary" to="/questions" style="margin-top: 8px">开始下一题</RouterLink>
        </div>
      </div>
    </template>
  </div>
</template>
