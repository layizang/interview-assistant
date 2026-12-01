<script setup>
import { onMounted, ref } from 'vue'
import { myAnswers } from '@/api'
import PageHeader from '@/components/PageHeader.vue'
import StateBlock from '@/components/StateBlock.vue'
import AnswerCard from '@/components/AnswerCard.vue'
import PaginationBar from '@/components/PaginationBar.vue'

const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await myAnswers({ page: page.value, size })
    list.value = res.list || []
    total.value = res.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function changePage(p) {
  page.value = p
  load()
}

onMounted(load)
</script>

<template>
  <div>
    <RouterLink class="back mobile-only" to="/profile">← 我的</RouterLink>
    <PageHeader title="我的作答" subtitle="按提交时间倒序，点进去看评估结果" />

    <StateBlock
      :loading="loading"
      :error="error"
      :empty="!list.length"
      empty-text="还没有作答记录，去题库挑一道"
    >
      <AnswerCard v-for="a in list" :key="a.id" :answer="a" />
      <PaginationBar :page="page" :size="size" :total="total" @change="changePage" />
    </StateBlock>
  </div>
</template>
