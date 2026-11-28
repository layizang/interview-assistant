<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createQuestion, getAnswer, getEvaluation, reEvaluate, streamEvaluation } from '@/api'
import { generateFollowUpQuestion } from '@/api/assistant'
import { dimName } from '@/constants/dimensions'
import { toast } from '@/stores/toast'
import PageHeader from '@/components/PageHeader.vue'
import StatusTag from '@/components/StatusTag.vue'
import DimensionBar from '@/components/DimensionBar.vue'
import QuestionFormDialog from '@/components/QuestionFormDialog.vue'

const route = useRoute()
const router = useRouter()

const answer = ref(null)
const evaluation = ref(null)
const streamText = ref('')
const streaming = ref(false)
const loading = ref(true)
const error = ref('')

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
  stopStream = streamEvaluation(route.params.id, async evt => {
    if (evt.event === 'chunk') {
      streamText.value += evt.data.text || ''
    } else if (evt.event === 'done') {
      streaming.value = false
      streamText.value = ''
      await load()
    } else if (evt.event === 'error') {
      await handleStreamError()
    }
  })
}

/** 中途失败：半截内容不是结果，清掉并刷新出 FAILED / 重试入口 */
async function handleStreamError() {
  streaming.value = false
  streamText.value = ''
  try {
    await refreshAnswer()
  } catch {
    // 刷新失败保留原有错误提示
  }
  // 状态仍是 SUBMITTED 说明只是连接抖动，退化为轮询；FAILED 则不再继续
  if (answer.value?.status === 'SUBMITTED') {
    startPolling()
  }
}

/** 只刷新数据，不触发重新建流，避免失败后无限重连 */
async function refreshAnswer() {
  const data = await getAnswer(route.params.id)
  answer.value = data
  evaluation.value = data.evaluation || null
}

function startPolling() {
  let times = 0
  clearInterval(pollTimer)
  pollTimer = setInterval(async () => {
    if (++times > 20) return clearInterval(pollTimer)
    try {
      const data = await getEvaluation(route.params.id)
      // 出评或失败都要停：失败时也要刷新，才能显示重试按钮
      if (data && (data.status === 'FAILED' || data.evaluation)) {
        clearInterval(pollTimer)
        await refreshAnswer()
      }
    } catch {
      clearInterval(pollTimer)
    }
  }, 3000)
}

async function retry() {
  try {
    await reEvaluate(route.params.id)
    toast('已重新投递评估', 'success')
    await load()
  } catch (e) {
    error.value = e.message
  }
}

const genOpen = ref(false)
const generated = ref(null)
const savingQuestion = ref(false)

const generatedForm = computed(() => {
  if (!generated.value) return null
  const { tagNames, ...rest } = generated.value
  return { ...rest, tagNames: (tagNames || []).join(',') }
})

async function followUp() {
  generated.value = await generateFollowUpQuestion(route.params.id)
  genOpen.value = true
}

async function saveGenerated(payload) {
  savingQuestion.value = true
  try {
    const id = await createQuestion(payload)
    genOpen.value = false
    toast('题目已入库', 'success')
    router.push(`/questions/${id}`)
  } catch {
    // axios 拦截器已提示
  } finally {
    savingQuestion.value = false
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

    <div v-if="loading" class="state-block">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>

    <template v-else-if="answer">
      <PageHeader
        :title="answer.questionTitle || '作答详情'"
        :subtitle="`提交于 ${answer.submitTime || '-'}`"
      >
        <StatusTag :status="answer.status" />
      </PageHeader>

      <div class="card">
        <h3>我的作答</h3>
        <div class="content-block">{{ answer.content }}</div>
      </div>

      <pre v-if="streaming || streamText" class="card stream">{{ streamText }}</pre>

      <div v-if="!evaluation && answer.status === 'SUBMITTED'" class="card">
        <h3>AI 正在评估…</h3>
        <p class="muted small">首次评估约需 10~30 秒</p>
      </div>

      <div v-if="answer.status === 'FAILED' && !evaluation" class="card">
        <h3>评估失败</h3>
        <p class="muted small">可以重新投递一次评估。</p>
        <button class="btn primary" @click="retry">重新评估</button>
      </div>

      <template v-if="evaluation">
        <div class="card">
          <h3>四个维度</h3>
          <div class="dims">
            <DimensionBar
              v-for="d in evaluation.dimensions"
              :key="d.key"
              :name="d.name || dimName(d.key)"
              :value="d.level"
              :display="`${d.level} / 5`"
              :comment="d.comment"
            />
          </div>
        </div>

        <div v-if="evaluation.gaps && evaluation.gaps.length" class="card">
          <h3>缺失点</h3>
          <ul class="plain-list">
            <li v-for="(g, i) in evaluation.gaps" :key="i">{{ g }}</li>
          </ul>
        </div>

        <div v-if="evaluation.nextAction" class="card highlight">
          <h3>下一步</h3>
          <p>{{ evaluation.nextAction }}</p>
        </div>

        <div class="card">
          <h3>
            AI 参考答案
            <span class="muted small">（prompt {{ evaluation.promptVersion || '-' }}）</span>
          </h3>
          <div class="content-block">{{ evaluation.aiAnswer }}</div>
        </div>

        <div class="card">
          <h3>继续练</h3>
          <p class="muted small">基于这道题、你的作答和 gaps，生成一道相关但不重复的题。</p>
          <button class="btn primary" @click="followUp">再练一道</button>
        </div>
      </template>
    </template>

    <QuestionFormDialog
      :open="genOpen"
      :initial="generatedForm"
      heading="AI 追问 · 确认题目"
      :saving="savingQuestion"
      @close="genOpen = false"
      @submit="saveGenerated"
    />
  </div>
</template>
