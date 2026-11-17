<script setup>
import { onMounted, reactive, ref } from 'vue'
import {
  listQuestions, getQuestion, createQuestion, updateQuestion, deleteQuestion, favorite, unfavorite
} from '@/api'
import { toast } from '@/stores/toast'
import PageHeader from '@/components/PageHeader.vue'
import QuestionFilters from '@/components/QuestionFilters.vue'
import QuestionCard from '@/components/QuestionCard.vue'
import QuestionFormDialog from '@/components/QuestionFormDialog.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import PaginationBar from '@/components/PaginationBar.vue'
import StateBlock from '@/components/StateBlock.vue'

const filters = reactive({ keyword: '', category: '', difficulty: '', favorited: false })
const page = ref(1)
const size = 10
const data = reactive({ list: [], total: 0 })
const loading = ref(false)
const error = ref('')

const showForm = ref(false)
const editingId = ref(null)
const editingInitial = ref(null)
const saving = ref(false)

const removeTarget = ref(null)
const removing = ref(false)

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

function changePage(p) {
  page.value = p
  load()
}

async function toggleFav(q) {
  try {
    if (q.favorited) await unfavorite(q.id)
    else await favorite(q.id)
    q.favorited = !q.favorited
  } catch {
    // 错误提示由 axios 拦截器统一弹出
  }
}

function openAdd() {
  editingId.value = null
  editingInitial.value = null
  showForm.value = true
}

async function openEdit(q) {
  try {
    const detail = await getQuestion(q.id)
    editingId.value = q.id
    editingInitial.value = {
      title: detail.title || '',
      content: detail.content || '',
      category: detail.category || 'Java',
      difficulty: detail.difficulty || 2,
      source: detail.source || '',
      tagNames: (detail.tags || []).map(t => t.name).join(',')
    }
    showForm.value = true
  } catch (e) {
    error.value = e.message
  }
}

async function submitForm(payload) {
  saving.value = true
  try {
    if (editingId.value) {
      await updateQuestion(editingId.value, payload)
      toast('题目已更新', 'success')
      showForm.value = false
      load()
    } else {
      await createQuestion(payload)
      toast('题目已新增', 'success')
      showForm.value = false
      search()
    }
  } catch (e) {
    error.value = e.message
  } finally {
    saving.value = false
  }
}

function askRemove(q) {
  removeTarget.value = q
}

async function confirmRemove() {
  if (!removeTarget.value) return
  removing.value = true
  try {
    await deleteQuestion(removeTarget.value.id)
    toast('题目已删除', 'success')
    removeTarget.value = null
    // 删掉当前页最后一条时回退一页
    if (data.list.length === 1 && page.value > 1) page.value -= 1
    load()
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
    <PageHeader title="题库" subtitle="按分类、难度、标签筛选；答完再对照 AI 评估">
      <button class="btn primary" @click="openAdd">新增题目</button>
    </PageHeader>

    <QuestionFilters :filters="filters" @search="search" />

    <StateBlock
      :loading="loading"
      :error="error"
      :empty="!data.list.length"
      empty-text="还没有题目，点「新增题目」开始"
    >
      <QuestionCard
        v-for="q in data.list"
        :key="q.id"
        :question="q"
        @favorite="toggleFav"
        @edit="openEdit"
        @remove="askRemove"
      />
      <PaginationBar :page="page" :size="size" :total="data.total" @change="changePage" />
    </StateBlock>

    <QuestionFormDialog
      :open="showForm"
      :initial="editingInitial"
      :saving="saving"
      @close="showForm = false"
      @submit="submitForm"
    />

    <ConfirmDialog
      :open="!!removeTarget"
      title="删除题目"
      :message="removeTarget ? `确定删除「${removeTarget.title}」？删除后不会出现在题库里。` : ''"
      confirm-text="删除"
      danger
      :loading="removing"
      @cancel="removeTarget = null"
      @confirm="confirmRemove"
    />
  </div>
</template>
