<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getAnswer, getEvaluation, reEvaluate, sharePost, streamEvaluation } from '@/api'
import StatusTag from '@/components/StatusTag.vue'

const route = useRoute()

const answer = ref(null)
const evaluation = ref(null)
const streamText = ref('')
const streaming = ref(false)
const loading = ref(true)
const error = ref('')

const DIM_NAME = { tech: '技术点覆盖', logic: '逻辑顺序', depth: '深度', expression: '表达' }

const showShare = ref(false)
const shareTitle = ref('')
const shareMyAnswer = ref(false)
const shareDone = ref(false)

function openShare() {
  shareTitle.value = answer.value?.questionTitle || '这题的分析'
  shareMyAnswer.value = false
  showShare.value = true
}

async function doShare() {
  try {
    await sharePost({
      answerId: route.params.id,
      title: shareTitle.value.trim(),
      shareMyAnswer: shareMyAnswer.value
    })
    showShare.value = false
    shareDone.value = true
  } catch (e) {
    error.value = e.message
  }
}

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
          <button v-if="evaluation" class="btn" @click="openShare">
            {{ shareDone ? '已分享' : '分享到社区' }}
          </button>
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

      <!-- 分享到社区 -->
      <div v-if="showShare" class="modal-mask" @click.self="showShare = false">
        <form class="card modal" @submit.prevent="doShare">
          <h3>分享到社区</h3>
          <label>标题<input v-model="shareTitle" maxlength="200" required></label>
          <p class="muted small">
            默认只分享题目、四维分析、缺失点和 AI 参考答案。
          </p>
          <label class="inline-check" style="flex-direction: row">
            <input v-model="shareMyAnswer" type="checkbox">
            同时公开我的作答原文（别人会看到你写了什么）
          </label>
          <div class="modal-actions">
            <button type="button" class="btn" @click="showShare = false">取消</button>
            <button type="submit" class="btn primary">发布</button>
          </div>
        </form>
      </div>
    </template>
  </div>
</template>
