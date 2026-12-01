import { createRouter, createWebHistory } from 'vue-router'
import { auth } from '@/stores/auth'

const routes = [
  { path: '/', name: 'home', component: () => import('@/views/HomeView.vue') },
  { path: '/assistant', name: 'assistant', component: () => import('@/views/AssistantView.vue') },
  { path: '/settings', name: 'settings', component: () => import('@/views/AiSettingsView.vue') },
  { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { public: true } },
  { path: '/questions', name: 'questions', component: () => import('@/views/QuestionsView.vue') },
  { path: '/questions/:id', name: 'question', component: () => import('@/views/QuestionDetailView.vue') },
  { path: '/answers', name: 'answers', component: () => import('@/views/MyAnswersView.vue') },
  { path: '/answers/:id', name: 'answer', component: () => import('@/views/AnswerDetailView.vue') },
  { path: '/stats', name: 'stats', component: () => import('@/views/StatsView.vue') },
  { path: '/profile', name: 'profile', component: () => import('@/views/ProfileView.vue') },
  { path: '/:pathMatch(.*)*', redirect: '/questions' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(to => {
  if (!to.meta.public && !auth.loggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && auth.loggedIn) {
    return { path: '/questions' }
  }
})

export default router
