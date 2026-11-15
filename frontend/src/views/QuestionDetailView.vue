<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { createAnswer, getQuestion, myAnswers, submitAnswer, updateAnswer } from '@/api'
import StatusTag from '@/components/StatusTag.vue'

const route = useRoute()
const router = useRouter()

const question = ref(null)
const history = ref([])
const draftId = ref(null)
const content = ref('')
const loading = ref(false)
const busy = ref(false)
const error = ref('')

const wordCount = computed(() => content.value.trim().length)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [q, mine] = await Promise.all([
      getQuestion(route.params.id),
      myAnswers({ questionId: route.params.id, page: 1, size: 20 })
    ])
    question.value = q
    const list = mine.list || []
    const draft = list.find(a => a.status === 'DRAFT')
    draftId.value = draft ? draft.id : null
    content.value = draft ? draft.content : ''
    history.value = list.filter(a => a.status !== 'DRAFT')
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function persist() {
  if (draftId.value) {
    await updateAnswer(draftId.value, { content: content.value.trim() })
  } else {
    const created = await createAnswer({ questionId: route.params.id, content: content.value.trim() })
    draftId.value = created.id
  }
}

async function saveDraft() {
  if (!wordCount.value) return (error.value = '先写点东西')
  busy.value = true
  try {
    await persist()
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

async function submit() {
  if (wordCount.value < 20) return (error.value = '至少写 20 字再提交')
  if (!confirm('提交后不可修改，确定提交？')) return
  busy.value = true
  try {
    await persist()
    await submitAnswer(draftId.value)
    router.push(`/answers/${draftId.value}`)
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <RouterLink class="back" to="/questions">← 返回题库</RouterLink>

    <div v-if="loading" class="loading">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>

    <template v-else-if="question">
      <div class="card">
        <div class="row">
          <h2 class="question-title">{{ question.title }}</h2>
          <span class="tag">{{ question.category || '未分类' }}</span>
          <span class="tag">难度 {{ question.difficulty }}</span>
        </div>
        <div class="content-block">{{ question.content }}</div>
      </div>

      <div class="card">
        <h3>我的作答</h3>
        <p class="muted small">提交后不可修改，提交即触发 AI 评估。先自己答完再看参考答案。</p>
        <textarea v-model="content" rows="10" placeholder="写下你的回答…"></textarea>
        <div class="row right">
          <span class="muted small">{{ wordCount }} 字</span>
          <button class="btn" :disabled="busy" @click="saveDraft">保存草稿</button>
          <button class="btn primary" :disabled="busy" @click="submit">提交并评估</button>
        </div>
      </div>

      <div v-if="history.length" class="card">
        <h3>作答历史</h3>
        <div v-for="a in history" :key="a.id" class="row history-row">
          <RouterLink :to="`/answers/${a.id}`">{{ a.submitTime || a.id }}</RouterLink>
          <StatusTag :status="a.status" />
          <span class="muted">{{ a.wordCount }} 字</span>
        </div>
      </div>
    </template>
  </div>
</template>
