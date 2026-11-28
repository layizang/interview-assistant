/**
 * AI 助手（第二阶段）的前端数据层。
 *
 * 后端接口尚未实现，这里先用内存 mock，保证界面可以独立预览。
 * 约定路径（后端就绪后替换本文件实现，页面不用改）：
 *   GET    /assistant/conversations
 *   POST   /assistant/conversations
 *   DELETE /assistant/conversations/{id}
 *   GET    /assistant/conversations/{id}/messages
 *   POST   /assistant/conversations/{id}/archive
 *   GET    /assistant/profile
 *   PUT    /assistant/profile
 *   GET    /assistant/impressions
 *   DELETE /assistant/impressions/{id}
 *   DELETE /assistant/impressions
 *   POST   /assistant/questions/generate
 *   POST   /answers/{id}/follow-up
 *
 * 聊天是流式的，接后端时参考 api/index.js 里的 streamEvaluation：
 * fetch + Authorization 头 + 逐块解析 SSE。
 */

let idSeq = 100
const nextId = () => ++idSeq

const conversations = [
  { id: 1, title: '我最近哪块最弱', updatedAt: '今天 20:14', archiveStatus: 'SUCCESS' },
  { id: 2, title: '线程池怎么答', updatedAt: '昨天 21:02', archiveStatus: 'FAILED' }
]

const messages = new Map([
  [1, [
    { id: 1, role: 'user', content: '我最近哪块最弱？' },
    { id: 2, role: 'assistant', content: '从你最近 12 次评估看，depth 均分 2.4，是四个维度里最低的；tech 3.8 最稳。\n\n你答锁升级时结论都对，但没展开“为什么不可逆”和偏向锁废弃。建议下次答并发题先给时间线，再补边界条件。\n\n要不要我基于你的 gaps 出两道题？' }
  ]],
  [2, [
    { id: 3, role: 'user', content: '线程池的核心参数怎么答才有深度？' },
    { id: 4, role: 'assistant', content: '先给结论：线程池的本质是“复用 + 排队 + 拒绝”三件事。\n\n再展开：core/max 决定常驻与峰值，队列决定缓冲，拒绝策略是兜底。深度体现在讲清它们之间的联动，比如队列满才扩到 max、无界队列永远不会触发扩容。' }
  ]]
])

const profile = {
  callMe: '',
  background: '一名想做 Java 后端开发的大学生',
  toneExtra: '',
  personaExtra: ''
}

/* AI 对用户的画像：多条短判断，用户可删不可改 */
const impressions = [
  { id: 1, content: '他遇到卡住的问题会先自己查资料，实在不行才开口问。', createTime: '2026-11-24 21:10:00' },
  { id: 2, content: '回答问题时习惯先给结论，再补原因和边界。', createTime: '2026-11-24 21:12:00' }
]

const QUESTION_POOL = [
  {
    title: '偏向锁为什么被废弃？',
    content: 'JDK 15 起偏向锁默认关闭并在后续版本移除。请说明偏向锁解决什么问题、为什么收益不再成立，以及它对锁升级路径的影响。',
    category: 'Java',
    difficulty: 2,
    tagNames: ['并发', 'JVM'],
    source: 'AI生成'
  },
  {
    title: '线程池队列满之后发生了什么？',
    content: '结合 corePoolSize、maximumPoolSize 和拒绝策略，说明任务提交后线程池的完整判断顺序，并指出使用无界队列时的一个隐患。',
    category: 'Java',
    difficulty: 2,
    tagNames: ['并发', '线程池'],
    source: 'AI生成'
  },
  {
    title: 'MVCC 能不能完全避免幻读？',
    content: '说明快照读与当前读的区别，并解释 InnoDB 在可重复读隔离级别下如何用间隙锁处理幻读。',
    category: 'MySQL',
    difficulty: 3,
    tagNames: ['事务', 'MVCC'],
    source: 'AI生成'
  }
]
let questionCursor = 0

function pushMessage(conversationId, message) {
  if (!messages.has(conversationId)) messages.set(conversationId, [])
  messages.get(conversationId).push(message)
}

function touchConversation(conversationId, firstUserText) {
  const conv = conversations.find(c => c.id === conversationId)
  if (!conv) return
  conv.updatedAt = '刚刚'
  if (firstUserText && (conv.title === '新对话' || !conv.title)) {
    conv.title = firstUserText.slice(0, 18)
  }
  conversations.sort((a, b) => (a.updatedAt === '刚刚' ? -1 : b.updatedAt === '刚刚' ? 1 : 0))
}

/* ---------------- 会话 ---------------- */

export const listAssistantConversations = () =>
  Promise.resolve(conversations.map(c => ({ ...c })))

export const createAssistantConversation = () => {
  const conv = { id: nextId(), title: '新对话', updatedAt: '刚刚', archiveStatus: 'NONE' }
  conversations.unshift(conv)
  messages.set(conv.id, [])
  return Promise.resolve({ ...conv })
}

export const deleteAssistantConversation = id => {
  const idx = conversations.findIndex(c => c.id === id)
  if (idx >= 0) conversations.splice(idx, 1)
  messages.delete(id)
  return Promise.resolve()
}

export const listAssistantMessages = id =>
  Promise.resolve((messages.get(id) || []).map(m => ({ ...m })))

/* 归档：异步，接口立即返回 PROCESSING，后台生成完成后变 SUCCESS */
export const archiveConversation = id => {
  const conv = conversations.find(c => c.id === id)
  if (!conv) return Promise.reject(new Error('会话不存在'))
  if (conv.archiveStatus === 'PROCESSING') return Promise.reject(new Error('归档处理中'))
  conv.archiveStatus = 'PROCESSING'
  setTimeout(() => {
    conv.archiveStatus = 'SUCCESS'
  }, 1200)
  return Promise.resolve({ archiveId: nextId(), status: 'PROCESSING' })
}

/* ---------------- 人格配置 ---------------- */

export const getAssistantProfile = () => Promise.resolve({ ...profile })

export const saveAssistantProfile = data => {
  Object.assign(profile, data)
  return Promise.resolve({ ...profile })
}

/* ---------------- 画像 ---------------- */

export const listImpressions = () =>
  Promise.resolve(impressions.map(i => ({ ...i })))

export const deleteImpression = id => {
  const idx = impressions.findIndex(i => i.id === id)
  if (idx >= 0) impressions.splice(idx, 1)
  return Promise.resolve()
}

export const clearImpressions = () => {
  const deleted = impressions.length
  impressions.splice(0, impressions.length)
  return Promise.resolve({ deleted })
}

/* ---------------- 出题 ---------------- */

export const generateAssistantQuestion = () => {
  const q = QUESTION_POOL[questionCursor % QUESTION_POOL.length]
  questionCursor += 1
  return Promise.resolve({ ...q })
}

export const generateFollowUpQuestion = () => {
  const q = QUESTION_POOL[questionCursor % QUESTION_POOL.length]
  questionCursor += 1
  return Promise.resolve({ ...q, source: 'AI追问' })
}

/* ---------------- 聊天（mock 流式） ---------------- */

function buildReply(input) {
  if (/最弱|短板|薄弱|哪块/.test(input)) {
    return '从你最近 12 次评估看，depth 均分 2.4，是四个维度里最低的；tech 3.8 最稳。\n\n你答锁升级时结论都对，但没展开“为什么不可逆”和偏向锁废弃。建议下次答并发题先给时间线，再补边界条件。'
  }
  if (/计划|怎么学|路线|安排/.test(input)) {
    return '按你现在的进度，我建议把复习拆成两块：\n\n1. 先把 gaps 里重复出现的点单独过一遍，比如锁升级、线程池队列；\n2. 每周挑两个已评估的作答重新讲一遍，讲的时候先结论后原因。\n\n需要我按你的弱项维度排一个一周清单吗？'
  }
  if (/出题|练一道|再来一道|题目/.test(input)) {
    return '可以。点右上角「基于对话出题」，我会结合刚才聊的内容出一道相关但不重复的题，先给你预览，你确认后再存进题库。'
  }
  if (/锁|synchronized|并发/.test(input)) {
    return '你上次答锁升级停在“无锁 → 偏向锁 → 轻量级 → 重量级”，这是主干。补深度可以讲两点：\n\n一是升级单向，降级只在特定条件下发生；二是偏向锁已经废弃，原因是维护成本和收益不匹配。\n\n这两点正好是你 gaps 里缺的。'
  }
  return '我看了下你的作答记录。这个问题可以拆成“结论、原理、边界”三层来答，先给一句话结论，再补为什么，最后说一个容易踩的坑。\n\n你可以先把你的思路说一遍，我按四维给你提改进点。'
}

export function streamAssistantChat(conversationId, content, onEvent) {
  const userMessage = { id: nextId(), role: 'user', content }
  pushMessage(conversationId, userMessage)
  touchConversation(conversationId, content)

  const reply = buildReply(content)
  let cancelled = false
  let tickTimer = null
  const startTimer = setTimeout(() => {
    let i = 0
    const tick = () => {
      if (cancelled) return
      const step = 2 + Math.floor(Math.random() * 3)
      const chunk = reply.slice(i, i + step)
      i += step
      if (chunk) onEvent({ event: 'chunk', data: { text: chunk } })
      if (i >= reply.length) {
        pushMessage(conversationId, { id: nextId(), role: 'assistant', content: reply })
        onEvent({ event: 'done', data: { text: reply } })
        return
      }
      tickTimer = setTimeout(tick, 35)
    }
    tick()
  }, 350)

  return () => {
    cancelled = true
    clearTimeout(startTimer)
    clearTimeout(tickTimer)
  }
}
