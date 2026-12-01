<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { auth } from '@/stores/auth'
import { toasts } from '@/stores/toast'
import ConfirmDialog from '@/components/ConfirmDialog.vue'

const route = useRoute()
const router = useRouter()
const logoutOpen = ref(false)

/* 详情页和登录页不显示底部 Tab，避免遮挡正文与返回 */
const HIDE_TABS = ['question', 'answer', 'login']
const showTabs = computed(() => auth.loggedIn && !HIDE_TABS.includes(route.name))

/* 「我的作答 / 统计 / AI 设置」都归到「我的」这个 Tab 下高亮 */
const tabActive = computed(() => {
  const name = route.name
  if (['answers', 'stats', 'settings', 'profile'].includes(name)) return 'profile'
  return name
})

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

  <main class="main" :class="{ 'assistant-main': route.name === 'assistant' }">
    <RouterView />
  </main>

  <nav v-if="showTabs" class="tabbar">
    <RouterLink to="/" class="tab-item" :class="{ active: tabActive === 'home' }">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M3 10.5 12 3l9 7.5" />
        <path d="M5 9.5V21h14V9.5" />
      </svg>
      首页
    </RouterLink>
    <RouterLink to="/questions" class="tab-item" :class="{ active: tabActive === 'questions' }">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M8 6h13M8 12h13M8 18h13" />
        <circle cx="3.5" cy="6" r="1" fill="currentColor" />
        <circle cx="3.5" cy="12" r="1" fill="currentColor" />
        <circle cx="3.5" cy="18" r="1" fill="currentColor" />
      </svg>
      题库
    </RouterLink>
    <RouterLink to="/assistant" class="tab-item" :class="{ active: tabActive === 'assistant' }">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <path d="M21 12a8 8 0 0 1-8 8H8l-5 3 1.4-4.2A8 8 0 1 1 21 12Z" />
      </svg>
      助手
    </RouterLink>
    <RouterLink to="/profile" class="tab-item" :class="{ active: tabActive === 'profile' }">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
        <circle cx="12" cy="8" r="4" />
        <path d="M4 21c0-4 3.6-6.5 8-6.5s8 2.5 8 6.5" />
      </svg>
      我的
    </RouterLink>
  </nav>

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
