<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listQuestions, createQuestion, favorite, unfavorite } from '@/api'
import StatusTag from '@/components/StatusTag.vue'

const filters = reactive({ keyword: '', category: '', difficulty: '', favorited: false })
const page = ref(1)
const size = 10
const data = reactive({ list: [], total: 0 })
const loading = ref(false)
const error = ref('')

const showAdd = ref(false)
const form = reactive({ title: '', content: '', category: 'Java', difficulty: 2, tagNames: '', source: '' })

const CATEGORIES = ['Java', 'MySQL', 'Redis', '算法', '项目']

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await listQuestions({
      page: page.value,
      size,
      keyword: filters.keyword || undefined,
      category: filters.category || undefined,
      difficulty: filters.difficulty || undefined,
      favorited: filters.favorited ? 1 : undefined
    })
    data.list = res.list || []
    data.total = res.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function turn(delta) {
  page.value += delta
  load()
}

async function toggleFav(q) {
  try {
    if (q.favorited) await unfavorite(q.id)
    else await favorite(q.id)
    q.favorited = !q.favorited
  } catch (e) {
    error.value = e.message
  }
}

async function saveQuestion() {
  try {
    await createQuestion({
      ...form,
      difficulty: Number(form.difficulty),
      tagNames: form.tagNames.split(',').map(s => s.trim()).filter(Boolean)
    })
    showAdd.value = false
    Object.assign(form, { title: '', content: '', category: 'Java', difficulty: 2, tagNames: '', source: '' })
    search()
  } catch (e) {
    error.value = e.message
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="toolbar">
      <input v-model="filters.keyword" placeholder="搜索标题/正文" @keyup.enter="search">
      <select v-model="filters.category" @change="search">
        <option value="">全部分类</option>
        <option v-for="c in CATEGORIES" :key="c" :value="c">{{ c }}</option>
      </select>
      <select v-model="filters.difficulty" @change="search">
        <option value="">全部难度</option>
        <option value="1">简单</option>
        <option value="2">中等</option>
        <option value="3">困难</option>
      </select>
      <label class="inline-check">
        <input v-model="filters.favorited" type="checkbox" @change="search"> 只看收藏
      </label>
      <button class="btn" @click="search">筛选</button>
      <button class="btn primary" @click="showAdd = true">新增题目</button>
    </div>

    <p v-if="error" class="card error-box">{{ error }}</p>
    <div v-if="loading" class="loading">加载中…</div>
    <div v-else-if="!data.list.length" class="card empty">还没有题目，点「新增题目」开始</div>

    <div v-for="q in data.list" :key="q.id" class="card">
      <div class="row">
        <RouterLink class="title" :to="`/questions/${q.id}`">{{ q.title }}</RouterLink>
        <span class="tag">{{ q.category || '未分类' }}</span>
        <span class="tag">难度 {{ q.difficulty }}</span>
        <StatusTag :status="q.myAnswerStatus" />
      </div>
      <div class="row sub">
        <span class="muted">作答 {{ q.answerCount }}</span>
        <span class="chips">
          <span v-for="t in q.tags" :key="t.id" class="chip">{{ t.name }}</span>
        </span>
        <button class="btn-mini" @click="toggleFav(q)">
          {{ q.favorited ? '★ 已收藏' : '☆ 收藏' }}
        </button>
      </div>
    </div>

    <div class="pager">
      <button class="btn" :disabled="page <= 1" @click="turn(-1)">上一页</button>
      <span class="muted">{{ page }} / {{ Math.max(1, Math.ceil(data.total / size)) }}（共 {{ data.total }} 条）</span>
      <button class="btn" :disabled="page >= Math.max(1, Math.ceil(data.total / size))" @click="turn(1)">下一页</button>
    </div>

    <!-- 新增题目弹窗 -->
    <div v-if="showAdd" class="modal-mask" @click.self="showAdd = false">
      <form class="card modal" @submit.prevent="saveQuestion">
        <h3>新增题目</h3>
        <label>标题<input v-model="form.title" required maxlength="200"></label>
        <label>题目内容<textarea v-model="form.content" rows="5" required></textarea></label>
        <label>分类
          <select v-model="form.category">
            <option v-for="c in CATEGORIES" :key="c">{{ c }}</option>
          </select>
        </label>
        <label>难度
          <select v-model="form.difficulty">
            <option :value="1">简单</option>
            <option :value="2">中等</option>
            <option :value="3">困难</option>
          </select>
        </label>
        <label>标签（逗号分隔）<input v-model="form.tagNames" placeholder="并发,JUC"></label>
        <label>来源<input v-model="form.source" placeholder="字节一面"></label>
        <div class="modal-actions">
          <button type="button" class="btn" @click="showAdd = false">取消</button>
          <button type="submit" class="btn primary">保存</button>
        </div>
      </form>
    </div>
  </div>
</template>
