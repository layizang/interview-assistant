<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { auth } from '@/stores/auth'
import { toasts } from '@/stores/toast'
import ConfirmDialog from '@/components/ConfirmDialog.vue'

const router = useRouter()
const logoutOpen = ref(false)

function logout() {
  auth.clear()
  logoutOpen.value = false
  router.push('/login')
}
</script>

<template>
  <header class="topbar">
    <div class="brand"><span class="logo" aria-hidden="true"></span>AI 面试助手</div>

    <nav v-if="auth.loggedIn">
      <RouterLink to="/">首页</RouterLink>
      <RouterLink to="/assistant">助手</RouterLink>
      <RouterLink to="/settings">AI 设置</RouterLink>
      <RouterLink to="/questions">题库</RouterLink>
      <RouterLink to="/answers">我的作答</RouterLink>
      <RouterLink to="/stats">统计</RouterLink>
    </nav>

    <div v-if="auth.loggedIn" class="user">
      <span>{{ auth.nickname || '用户' }}</span>
      <a href="javascript:void(0)" @click="logoutOpen = true">退出</a>
    </div>
  </header>

  <main class="main">
    <RouterView />
  </main>

  <div class="toast-layer">
    <div v-for="t in toasts" :key="t.id" class="toast" :class="t.type">{{ t.message }}</div>
  </div>

  <ConfirmDialog
    :open="logoutOpen"
    title="退出登录"
    message="退出后需要重新登录才能继续作答。"
    confirm-text="退出"
    @cancel="logoutOpen = false"
    @confirm="logout"
  />
</template>
