<script setup>
import { onMounted, ref } from 'vue'
import { likePost, listPosts, unlikePost } from '@/api'

const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const sort = ref('latest')
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await listPosts({ page: page.value, size, sort: sort.value })
    list.value = res.list || []
    total.value = res.total || 0
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

function changeSort(s) {
  sort.value = s
  page.value = 1
  load()
}

function turn(delta) {
  page.value += delta
  load()
}

async function toggleLike(post) {
  try {
    const res = post.liked ? await unlikePost(post.id) : await likePost(post.id)
    post.liked = res.liked
    post.likeCount = res.likeCount
  } catch (e) {
    error.value = e.message
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="row" style="margin-bottom: 14px">
      <h2 style="flex: 1; margin: 0">社区</h2>
      <button class="btn" :class="{ primary: sort === 'latest' }" @click="changeSort('latest')">最新</button>
      <button class="btn" :class="{ primary: sort === 'hot' }" @click="changeSort('hot')">最热</button>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>
    <div v-else-if="!list.length" class="card empty">
      还没有人分享。答完一题后，在作答详情页点「分享到社区」。
    </div>

    <div v-for="p in list" :key="p.id" class="card">
      <div class="row">
        <RouterLink class="title" :to="`/community/${p.id}`">{{ p.title }}</RouterLink>
        <span v-if="p.mine" class="tag blue">我的</span>
      </div>
      <p class="muted small" style="margin: 6px 0">{{ p.excerpt }}</p>
      <div class="row sub muted small">
        <span>{{ p.authorName || '匿名' }}</span>
        <span>· {{ p.createTime }}</span>
        <span style="flex: 1"></span>
        <button class="btn-mini" @click="toggleLike(p)">
          {{ p.liked ? '♥' : '♡' }} {{ p.likeCount }}
        </button>
        <RouterLink class="btn-mini" :to="`/community/${p.id}`">💬 {{ p.commentCount }}</RouterLink>
      </div>
    </div>

    <div class="pager">
      <button class="btn" :disabled="page <= 1" @click="turn(-1)">上一页</button>
      <span class="muted">{{ page }} / {{ Math.max(1, Math.ceil(total / size)) }}</span>
      <button class="btn" :disabled="page >= Math.max(1, Math.ceil(total / size))" @click="turn(1)">下一页</button>
    </div>
  </div>
</template>
