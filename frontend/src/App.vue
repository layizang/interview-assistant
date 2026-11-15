<script setup>
import { useRouter } from 'vue-router'
import { auth } from '@/stores/auth'
import { toasts } from '@/stores/toast'

const router = useRouter()

function logout() {
  auth.clear()
  router.push('/login')
}
</script>

<template>
  <header class="topbar">
    <div class="brand">AI 面试助手</div>

    <nav v-if="auth.loggedIn">
      <RouterLink to="/">首页</RouterLink>
      <RouterLink to="/questions">题库</RouterLink>
      <RouterLink to="/answers">我的作答</RouterLink>
      <RouterLink to="/stats">统计</RouterLink>
    </nav>

    <div v-if="auth.loggedIn" class="user">
      <span>{{ auth.nickname || '用户' }}</span>
      <a href="javascript:void(0)" @click="logout">退出</a>
    </div>
  </header>

  <main class="main">
    <RouterView />
  </main>

  <div class="toast-layer">
    <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">{{ t.message }}</div>
  </div>
</template>
