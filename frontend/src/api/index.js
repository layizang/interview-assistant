import axios from 'axios'
import { auth } from '@/stores/auth'

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 30000
})

http.interceptors.request.use(config => {
  if (auth.token) {
    config.headers.Authorization = `Bearer ${auth.token}`
  }
  return config
})

// 后端约定：HTTP 恒 200，业务码在 body.code
http.interceptors.response.use(
  res => {
    const body = res.data
    if (body && body.code === 200) return body.data
    if (body && body.code === 401) {
      auth.clear()
      window.location.href = '/login'
      return Promise.reject(new Error(body.message || '登录已过期'))
    }
    return Promise.reject(new Error((body && body.message) || '请求失败'))
  },
  err => {
    if (err.response) {
      return Promise.reject(new Error(`HTTP ${err.response.status}`))
    }
    return Promise.reject(new Error('连不上后端，确认 8080 已启动'))
  }
)

/* ---------------- 认证 ---------------- */
export const register = data => http.post('/auth/register', data)
export const login = data => http.post('/auth/login', data)
export const getMe = () => http.get('/users/me')

/* ---------------- 题目 ---------------- */
export const listQuestions = params => http.get('/questions', { params })
export const getQuestion = id => http.get(`/questions/${id}`)
export const createQuestion = data => http.post('/questions', data)
export const updateQuestion = (id, data) => http.put(`/questions/${id}`, data)
export const deleteQuestion = id => http.delete(`/questions/${id}`)
export const listTags = () => http.get('/tags')

/* ---------------- 作答 ---------------- */
export const createAnswer = data => http.post('/answers', data)
export const updateAnswer = (id, data) => http.put(`/answers/${id}`, data)
export const submitAnswer = id => http.post(`/answers/${id}/submit`)
export const myAnswers = params => http.get('/answers/mine', { params })
export const getAnswer = id => http.get(`/answers/${id}`)
export const getEvaluation = id => http.get(`/answers/${id}/evaluation`)
export const reEvaluate = id => http.post(`/answers/${id}/evaluate`)

/* ---------------- 收藏 ---------------- */
export const favorite = id => http.post(`/questions/${id}/favorite`)
export const unfavorite = id => http.delete(`/questions/${id}/favorite`)
export const like = id => http.post(`/questions/${id}/like`)
export const unlike = id => http.delete(`/questions/${id}/like`)

/* ---------------- 社区 ---------------- */
export const sharePost = data => http.post('/posts', data)
export const removePost = id => http.delete(`/posts/${id}`)
export const listPosts = params => http.get('/posts', { params })
export const getPost = id => http.get(`/posts/${id}`)
export const listComments = (id, params) => http.get(`/posts/${id}/comments`, { params })
export const addComment = (id, data) => http.post(`/posts/${id}/comments`, data)
export const removeComment = id => http.delete(`/comments/${id}`)
export const likePost = id => http.post(`/posts/${id}/like`)
export const unlikePost = id => http.delete(`/posts/${id}/like`)

/* ---------------- 统计 ---------------- */
export const getStats = params => http.get('/stats/me', { params })

/**
 * SSE 流式评估。
 * 不用原生 EventSource：它无法携带 Authorization 头。
 * 返回一个可取消的函数，组件卸载时调用即可中断。
 */
export function streamEvaluation(answerId, onEvent) {
  const controller = new AbortController()

  ;(async () => {
    const res = await fetch(`/api/v1/answers/${answerId}/evaluation/stream`, {
      headers: {
        Authorization: `Bearer ${auth.token}`,
        Accept: 'text/event-stream'
      },
      signal: controller.signal
    })
    if (!res.ok || !res.body) {
      throw new Error(`SSE 连接失败 HTTP ${res.status}`)
    }

    const reader = res.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''

    while (true) {
      const { value, done } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })

      let idx
      while ((idx = buffer.indexOf('\n\n')) >= 0) {
        const raw = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        const evt = parseBlock(raw)
        if (evt) onEvent(evt)
      }
    }
  })().catch(err => {
    if (err.name !== 'AbortError') onEvent({ event: 'error', data: { message: err.message } })
  })

  return () => controller.abort()
}

function parseBlock(raw) {
  let event = 'message'
  const lines = []
  raw.split('\n').forEach(line => {
    if (line.startsWith('event:')) event = line.slice(6).trim()
    else if (line.startsWith('data:')) lines.push(line.slice(5).trim())
  })
  if (!lines.length) return null
  const text = lines.join('\n')
  try {
    return { event, data: JSON.parse(text) }
  } catch {
    return { event, data: text }
  }
}
