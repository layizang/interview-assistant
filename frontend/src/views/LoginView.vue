<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { login, register, getMe } from '@/api'
import { auth } from '@/stores/auth'
import { toast } from '@/stores/toast'

const router = useRouter()
const route = useRoute()

const mode = ref('login')
const username = ref('')
const password = ref('')
const nickname = ref('')
const loading = ref(false)
const error = ref('')

function toggle() {
  mode.value = mode.value === 'login' ? 'register' : 'login'
  error.value = ''
}

async function submit() {
  error.value = ''
  loading.value = true
  try {
    if (mode.value === 'register') {
      await register({ username: username.value.trim(), password: password.value, nickname: nickname.value.trim() })
      toast('注册成功，请登录', 'success')
      mode.value = 'login'
      password.value = ''
      return
    }
    const data = await login({ username: username.value.trim(), password: password.value })
    auth.save({ token: data.token })
    const me = await getMe()
    auth.save({ token: data.token, nickname: me.nickname || me.username, uid: me.id })
    router.push(route.query.redirect || '/questions')
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-wrap">
    <form class="card login-card" @submit.prevent="submit">
      <h2>{{ mode === 'login' ? '登录' : '注册' }}</h2>

      <label>用户名
        <input v-model="username" autocomplete="username" required minlength="4" placeholder="4~32 位">
      </label>
      <label>密码
        <input v-model="password" type="password" required minlength="8" placeholder="至少 8 位">
      </label>
      <label v-if="mode === 'register'">昵称（可选）
        <input v-model="nickname">
      </label>

      <p v-if="error" class="error-box">{{ error }}</p>

      <button class="btn primary" type="submit" :disabled="loading">
        {{ loading ? '处理中…' : (mode === 'login' ? '登录' : '注册') }}
      </button>

      <p class="switch">
        {{ mode === 'login' ? '没有账号？' : '已有账号？' }}
        <a @click="toggle">{{ mode === 'login' ? '去注册' : '去登录' }}</a>
      </p>
    </form>
  </div>
</template>
