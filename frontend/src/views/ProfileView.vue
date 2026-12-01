<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import PageHeader from '@/components/PageHeader.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import { auth } from '@/stores/auth'

const router = useRouter()
const logoutOpen = ref(false)

const initial = computed(() => (auth.nickname || '用').slice(0, 1).toUpperCase())

function logout() {
  auth.clear()
  logoutOpen.value = false
  router.push('/login')
}
</script>

<template>
  <div>
    <PageHeader title="我的" />

    <div class="card profile-card">
      <span class="avatar">{{ initial }}</span>
      <div class="profile-info">
        <b>{{ auth.nickname || '用户' }}</b>
        <p class="muted small">所有作答、评估和助手记忆都存在这个账号下</p>
      </div>
    </div>

    <nav class="card menu-list">
      <RouterLink class="menu-item" to="/answers">
        <span>我的作答</span>
        <span class="chevron">›</span>
      </RouterLink>
      <RouterLink class="menu-item" to="/stats">
        <span>统计</span>
        <span class="chevron">›</span>
      </RouterLink>
      <RouterLink class="menu-item" to="/settings">
        <span>AI 设置</span>
        <span class="chevron">›</span>
      </RouterLink>
      <button class="menu-item danger" @click="logoutOpen = true">
        <span>退出登录</span>
        <span class="chevron">›</span>
      </button>
    </nav>

    <ConfirmDialog
      :open="logoutOpen"
      title="退出登录"
      message="退出后需要重新登录才能继续作答。"
      confirm-text="退出"
      @cancel="logoutOpen = false"
      @confirm="logout"
    />
  </div>
</template>
