/**
 * AI 助手（第二阶段）的前端数据层，全部走后端真接口（api.md 第 7 节）。
 *
 * 已实现的后端接口：7.1~7.4 会话/消息、7.6~7.7 人格。
 * 尚未实现：7.5 流式聊天、7.8~7.9 出题、7.10 归档、7.11~7.13 画像。
 * 这些接口的调用方式已按契约写好，后端就绪即可直接联调，页面不用再改。
 *
 * 聊天是流式的，用 fetch 而非 EventSource：EventSource 无法携带 Authorization 头。
 */

import { auth } from '@/stores/auth'
import { http } from './index'

/* ---------------- 会话 ---------------- */

export const listAssistantConversations = async () => {
  const data = await http.get('/assistant/conversations', { params: { page: 1, size: 50 } })
  return data.list
}

export const createAssistantConversation = () => http.post('/assistant/conversations')

export const deleteAssistantConversation = id =>
  http.delete(`/assistant/conversations/${id}`)

/* 后端按 id 倒序返回（page=1 是最新一页），页面按时间正序展示，这里翻转一次 */
export const listAssistantMessages = async id => {
  const data = await http.get(`/assistant/conversations/${id}/messages`, {
    params: { page: 1, size: 50 }
  })
  return data.list.slice().reverse()
}

/* 归档：异步，接口立即返回 PROCESSING，后台生成完成后由 7.1 的 archiveStatus 反映 */
export const archiveConversation = id =>
  http.post(`/assistant/conversations/${id}/archive`)

/* ---------------- 人格配置 ---------------- */

export const getAssistantProfile = () => http.get('/assistant/profile')

export const saveAssistantProfile = data => http.put('/assistant/profile', data)

/* ---------------- 画像 ---------------- */

export const listImpressions = async () => {
  const data = await http.get('/assistant/impressions')
  return data.list
}

export const deleteImpression = id => http.delete(`/assistant/impressions/${id}`)

export const clearImpressions = () => http.delete('/assistant/impressions')

/* 收藏的画像每次聊天都会带上，未收藏的每次随机带几条 */
export const favoriteImpression = id => http.put(`/assistant/impressions/${id}/favorite`)

export const unfavoriteImpression = id => http.delete(`/assistant/impressions/${id}/favorite`)

/* ---------------- 出题 ---------------- */

export const generateAssistantQuestion = conversationId =>
  http.post('/assistant/questions/generate', { conversationId })

export const generateFollowUpQuestion = answerId =>
  http.post(`/answers/${answerId}/follow-up`)

/* ---------------- 聊天（SSE） ---------------- */

/**
 * 发送消息并接收流式回复。
 * 事件：meta / chunk / done / error，形状见 api.md 7.5。
 * 返回一个可取消的函数，切换会话或组件卸载时调用即可断开。
 */
export function streamAssistantChat(conversationId, content, onEvent) {
  const controller = new AbortController()

  ;(async () => {
    const res = await fetch(`/api/v1/assistant/conversations/${conversationId}/messages/stream`, {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${auth.token}`,
        'Content-Type': 'application/json',
        // 必须同时接受 JSON：建流前的业务错误（401/403/404/409/400）由全局异常处理
        // 返回 JSON 体，只写 text/event-stream 会导致内容协商失败、变成 500 空响应
        Accept: 'text/event-stream, application/json'
      },
      body: JSON.stringify({ content }),
      signal: controller.signal
    })

    // 建流前的错误（401/403/404/409）是 HTTP 200 + JSON 业务码，必须识别出来
    const contentType = res.headers.get('content-type') || ''
    if (!contentType.includes('text/event-stream')) {
      const body = await res.json().catch(() => ({}))
      throw new Error(body.message || `SSE 连接失败 HTTP ${res.status}`)
    }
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
