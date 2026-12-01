<script setup>
import { computed, onMounted, ref } from 'vue'
import { getStats } from '@/api'
import { DIM_KEYS, dimName } from '@/constants/dimensions'
import PageHeader from '@/components/PageHeader.vue'
import StateBlock from '@/components/StateBlock.vue'
import StatCard from '@/components/StatCard.vue'
import DimensionBar from '@/components/DimensionBar.vue'

const stats = ref(null)
const error = ref('')
const loading = ref(true)

const scores = computed(() => stats.value?.avgScores || {})

function scoreDisplay(key) {
  const v = scores.value[key]
  return v != null ? Number(v).toFixed(2) : '-'
}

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
    <RouterLink class="back mobile-only" to="/profile">← 我的</RouterLink>
    <PageHeader title="统计" subtitle="最近 30 天的作答情况与四维均分" />

    <StateBlock :loading="loading" :error="error" :empty="!stats" empty-text="还没有统计数据">
      <div class="cards-row">
        <StatCard label="累计作答" :value="stats.answerCount" />
        <StatCard label="已评估" :value="stats.evaluatedCount" />
        <StatCard label="连续天数" :value="stats.streakDays" />
        <StatCard label="最弱维度" :value="dimName(stats.weakestDimension) || '-'" />
      </div>

      <div class="card">
        <h3>维度均分</h3>
        <div class="dims">
          <DimensionBar
            v-for="k in DIM_KEYS"
            :key="k"
            :name="dimName(k)"
            :value="Number(scores[k]) || 0"
            :display="scoreDisplay(k)"
          />
        </div>
      </div>
    </StateBlock>
  </div>
</template>
