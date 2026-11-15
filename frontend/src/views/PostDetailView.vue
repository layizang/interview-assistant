<script setup>
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { addComment, getPost, likePost, listComments, removeComment, removePost, unlikePost } from '@/api'

const route = useRoute()

const post = ref(null)
const comments = ref([])
const newComment = ref('')
const loading = ref(true)
const error = ref('')

const DIM_NAME = { tech: '技术点覆盖', logic: '逻辑顺序', depth: '深度', expression: '表达' }

async function load() {
  loading.value = true
  error.value = ''
  try {
    post.value = await getPost(route.params.id)
    const res = await listComments(route.params.id, { page: 1, size: 50 })
    comments.value = res.list || []
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function toggleLike() {
  try {
    const res = post.value.liked ? await unlikePost(post.value.id) : await likePost(post.value.id)
    post.value.liked = res.liked
    post.value.likeCount = res.likeCount
  } catch (e) {
    error.value = e.message
  }
}

async function submitComment() {
  const content = newComment.value.trim()
  if (!content) return
  try {
    await addComment(post.value.id, { content })
    newComment.value = ''
    const res = await listComments(route.params.id, { page: 1, size: 50 })
    comments.value = res.list || []
    post.value.commentCount = comments.value.length
  } catch (e) {
    error.value = e.message
  }
}

async function delComment(c) {
  if (!confirm('删除这条评论？')) return
  try {
    await removeComment(c.id)
    comments.value = comments.value.filter(i => i.id !== c.id)
  } catch (e) {
    error.value = e.message
  }
}

async function unshare() {
  if (!confirm('取消分享？帖子会从社区消失，内容仍保留在你的作答里。')) return
  try {
    await removePost(post.value.id)
    history.back()
  } catch (e) {
    error.value = e.message
  }
}

onMounted(load)
</script>

<template>
  <div>
    <RouterLink class="back" to="/community">← 返回社区</RouterLink>

    <div v-if="loading" class="loading">加载中…</div>
    <p v-else-if="error" class="card error-box">{{ error }}</p>

    <template v-else-if="post">
      <div class="card">
        <div class="row">
          <h2 class="question-title">{{ post.title }}</h2>
          <button v-if="post.mine" class="btn-mini" @click="unshare">取消分享</button>
        </div>
        <p class="muted small">
          {{ post.authorName || '匿名' }} · {{ post.createTime }}
          <RouterLink v-if="post.questionId" :to="`/questions/${post.questionId}`">· 原题</RouterLink>
        </p>
        <div class="content-block">{{ post.questionContent }}</div>
      </div>

      <div v-if="post.myAnswer" class="card">
        <h3>分享者的作答</h3>
        <div class="content-block">{{ post.myAnswer }}</div>
      </div>

      <div class="card">
        <h3>四维度</h3>
        <div class="dims">
          <div v-for="d in post.dimensions" :key="d.key" class="dim">
            <div class="dim-head">
              <span>{{ d.name || DIM_NAME[d.key] || d.key }}</span>
              <span class="muted">{{ d.level }} / 5</span>
            </div>
            <div class="bar"><i :style="{ width: Math.min(100, (d.level || 0) * 20) + '%' }"></i></div>
            <p class="small">{{ d.comment }}</p>
          </div>
        </div>
      </div>

      <div v-if="post.gaps && post.gaps.length" class="card">
        <h3>缺失点</h3>
        <ul><li v-for="(g, i) in post.gaps" :key="i">{{ g }}</li></ul>
      </div>

      <div v-if="post.nextAction" class="card highlight">
        <h3>下一步</h3>
        <p>{{ post.nextAction }}</p>
      </div>

      <div class="card">
        <h3>AI 参考答案</h3>
        <div class="content-block">{{ post.aiAnswer }}</div>
      </div>

      <div class="card">
        <div class="row">
          <button class="btn" @click="toggleLike">
            {{ post.liked ? '♥ 已赞' : '♡ 点赞' }} {{ post.likeCount }}
          </button>
          <span class="muted small">{{ post.commentCount }} 条评论</span>
        </div>
      </div>

      <div class="card">
        <h3>评论</h3>
        <div v-if="!comments.length" class="empty">还没有评论</div>
        <div v-for="c in comments" :key="c.id" class="row history-row" style="align-items: flex-start">
          <div style="flex: 1">
            <div class="small muted">{{ c.userName || '匿名' }} · {{ c.createTime }}</div>
            <div>{{ c.content }}</div>
          </div>
          <button v-if="c.mine || post.mine" class="btn-mini" @click="delComment(c)">删除</button>
        </div>

        <div class="row" style="margin-top: 12px">
          <input v-model="newComment" placeholder="说点什么…" maxlength="500" style="flex: 1" @keyup.enter="submitComment">
          <button class="btn primary" @click="submitComment">发送</button>
        </div>
      </div>
    </template>
  </div>
</template>
