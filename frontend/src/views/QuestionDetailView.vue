<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  createAnswer, getQuestion, myAnswers, submitAnswer, updateAnswer,
  updateQuestion, deleteQuestion, favorite, unfavorite
} from '@/api'
import { toast } from '@/stores/toast'
import PageHeader from '@/components/PageHeader.vue'
import AnswerCard from '@/components/AnswerCard.vue'
import QuestionFormDialog from '@/components/QuestionFormDialog.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'

const route = useRoute()
const router = useRouter()

const question = ref(null)
const history = ref([])
const draftId = ref(null)
const content = ref('')
const loading = ref(false)
const busy = ref(false)
const error = ref('')

const showForm = ref(false)
const saving = ref(false)
const removeOpen = ref(false)
const removing = ref(false)

const wordCount = computed(() => content.value.trim().length)

const subtitle = computed(() => {
  if (!question.value) return ''
  return [
    question.value.category || '未分类',
    `难度 ${question.value.difficulty}`,
    question.value.source
  ].filter(Boolean).join(' · ')
})

const editInitial = computed(() => {
  if (!question.value) return null
  return {
    title: question.value.title || '',
    content: question.value.content || '',
    category: question.value.category || 'Java',
    difficulty: question.value.difficulty || 2,
    source: question.value.source || '',
    tagNames: (question.value.tags || []).map(t => t.name).join(',')
  }
})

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
  error.value = ''
  if (!wordCount.value) return (error.value = '先写点东西')
  busy.value = true
  try {
    await persist()
    toast('草稿已保存', 'success')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

async function submit() {
  error.value = ''
  if (wordCount.value < 20) return (error.value = '至少写 20 字再提交')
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

async function toggleFav() {
  if (!question.value) return
  try {
    if (question.value.favorited) await unfavorite(question.value.id)
    else await favorite(question.value.id)
    question.value.favorited = !question.value.favorited
  } catch {
    // 拦截器已提示
  }
}

async function submitForm(payload) {
  saving.value = true
  try {
    await updateQuestion(question.value.id, payload)
    toast('题目已更新', 'success')
    showForm.value = false
    await load()
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

async function confirmDelete() {
  removing.value = true
  try {
    await deleteQuestion(question.value.id)
    toast('题目已删除', 'success')
    router.push('/questions')
  } catch (e) {
    error.value = e.message
  } finally {
    removing.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <RouterLink class="back" to="/questions">← 返回题库</RouterLink>

    <div v-if="loading" class="state-block">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>

    <template v-else-if="question">
      <PageHeader :title="question.title" :subtitle="subtitle">
        <button class="btn" @click="toggleFav">
          {{ question.favorited ? '★ 已收藏' : '☆ 收藏' }}
        </button>
        <button class="btn" @click="showForm = true">编辑</button>
        <button class="btn danger-outline" @click="removeOpen = true">删除</button>
      </PageHeader>

      <div class="card">
        <div v-if="question.tags && question.tags.length" class="chips">
          <span v-for="t in question.tags" :key="t.id" class="chip">{{ t.name }}</span>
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
        <div class="list">
          <AnswerCard v-for="a in history" :key="a.id" :answer="a" plain />
        </div>
      </div>

      <QuestionFormDialog
        :open="showForm"
        :initial="editInitial"
        :saving="saving"
        @close="showForm = false"
        @submit="submitForm"
      />

      <ConfirmDialog
        :open="removeOpen"
        title="删除题目"
        :message="`确定删除「${question.title}」？删除后不会出现在题库里。`"
        confirm-text="删除"
        danger
        :loading="removing"
        @cancel="removeOpen = false"
        @confirm="confirmDelete"
      />
    </template>
  </div>
</template>
