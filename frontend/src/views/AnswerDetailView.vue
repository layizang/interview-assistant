<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getAnswer, getEvaluation, reEvaluate, streamEvaluation } from '@/api'
import StatusTag from '@/components/StatusTag.vue'

const route = useRoute()

const answer = ref(null)
const evaluation = ref(null)
const streamText = ref('')
const streaming = ref(false)
const loading = ref(true)
const error = ref('')

const DIM_NAME = { tech: '技术点覆盖', logic: '逻辑顺序', depth: '深度', expression: '表达' }

let stopStream = null
let pollTimer = null

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await getAnswer(route.params.id)
    answer.value = data
    evaluation.value = data.evaluation || null

    if (!data.evaluation && data.status === 'SUBMITTED') {
      startStream()
    }
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function startStream() {
  streaming.value = true
  streamText.value = ''
  stopStream = streamEvaluation(route.params.id, evt => {
    if (evt.event === 'chunk') {
      streamText.value += evt.data.text || ''
    } else if (evt.event === 'done') {
      streaming.value = false
      load()
    } else if (evt.event === 'error') {
      streaming.value = false
      // W7 之前 SSE 还没实现，退化成轮询，联调期不至于卡死
      startPolling()
    }
  })
}

function startPolling() {
  let times = 0
  clearInterval(pollTimer)
  pollTimer = setInterval(async () => {
    if (++times > 20) return clearInterval(pollTimer)
    try {
      const data = await getEvaluation(route.params.id)
      if (data && data.evaluation) {
        clearInterval(pollTimer)
        load()
      }
    } catch {
      clearInterval(pollTimer)
    }
  }, 3000)
}

async function retry() {
  try {
    await reEvaluate(route.params.id)
    await load()
  } catch (e) {
    error.value = e.message
  }
}

onMounted(load)
onBeforeUnmount(() => {
  if (stopStream) stopStream()
  clearInterval(pollTimer)
})
</script>

<template>
  <div>
    <RouterLink v-if="answer" class="back" :to="`/questions/${answer.questionId}`">← 返回题目</RouterLink>

    <div v-if="loading" class="loading">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>

    <template v-else-if="answer">
      <div class="card">
        <div class="row">
          <h2 class="question-title">{{ answer.questionTitle || '作答详情' }}</h2>
          <StatusTag :status="answer.status" />
        </div>
        <div class="content-block">{{ answer.content }}</div>
        <div class="muted small">提交于 {{ answer.submitTime || '-' }}</div>
      </div>

      <pre v-if="streaming || streamText" class="card stream">{{ streamText }}</pre>

      <div v-if="!evaluation && answer.status === 'SUBMITTED'" class="card">
        <h3>AI 正在评估…</h3>
        <p class="muted small">首次评估约需 10~30 秒</p>
      </div>

      <div v-if="answer.status === 'FAILED' && !evaluation" class="card">
        <h3>评估失败</h3>
        <button class="btn primary" @click="retry">重新评估</button>
      </div>

      <template v-if="evaluation">
        <div class="card">
          <h3>四个维度</h3>
          <div class="dims">
            <div v-for="d in evaluation.dimensions" :key="d.key" class="dim">
              <div class="dim-head">
                <span>{{ d.name || DIM_NAME[d.key] || d.key }}</span>
                <span class="muted">{{ d.level }} / 5</span>
              </div>
              <div class="bar"><i :style="{ width: Math.min(100, (d.level || 0) * 20) + '%' }"></i></div>
              <p class="small">{{ d.comment }}</p>
            </div>
          </div>
        </div>

        <div v-if="evaluation.gaps && evaluation.gaps.length" class="card">
          <h3>缺失点</h3>
          <ul>
            <li v-for="(g, i) in evaluation.gaps" :key="i">{{ g }}</li>
          </ul>
        </div>

        <div v-if="evaluation.nextAction" class="card highlight">
          <h3>下一步</h3>
          <p>{{ evaluation.nextAction }}</p>
        </div>

        <div class="card">
          <h3>AI 参考答案 <span class="muted small">（prompt {{ evaluation.promptVersion || '-' }}）</span></h3>
          <div class="content-block">{{ evaluation.aiAnswer }}</div>
        </div>
      </template>
    </template>
  </div>
</template>
