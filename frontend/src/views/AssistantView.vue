<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import QuestionFormDialog from '@/components/QuestionFormDialog.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import { createQuestion } from '@/api'
import { toast } from '@/stores/toast'
import {
  archiveConversation,
  createAssistantConversation,
  deleteAssistantConversation,
  generateAssistantQuestion,
  listAssistantConversations,
  listAssistantMessages,
  streamAssistantChat
} from '@/api/assistant'

const conversations = ref([])
const activeId = ref(null)
const messages = ref([])
const input = ref('')
const loading = ref(false)
const streaming = ref(false)
const streamText = ref('')
const scrollEl = ref(null)
const drawerOpen = ref(false)

const deleteId = ref(null)
const deleting = ref(false)

const genOpen = ref(false)
const generated = ref(null)
const savingQuestion = ref(false)

let stopStream = null

const activeConversation = computed(
  () => conversations.value.find(c => c.id === activeId.value) || null
)

const generatedForm = computed(() => {
  if (!generated.value) return null
  const { tagNames, ...rest } = generated.value
  return { ...rest, tagNames: (tagNames || []).join(',') }
})

async function loadConversations(selectFirst = true) {
  conversations.value = await listAssistantConversations()
  if (selectFirst && !activeId.value && conversations.value.length) {
    await selectConversation(conversations.value[0].id)
  }
}

async function selectConversation(id) {
  if (streaming.value) stopStream?.()
  stopStream = null
  streaming.value = false
  streamText.value = ''

  activeId.value = id
  drawerOpen.value = false
  loading.value = true
  try {
    messages.value = await listAssistantMessages(id)
  } finally {
    loading.value = false
  }
  // 必须等「加载中」被消息列表替换后再滚：否则滚的是空容器，打开会话停在第一条
  await scrollToBottom()
}

async function newConversation() {
  let conv
  try {
    conv = await createAssistantConversation()
  } catch {
    return
  }
  conversations.value.unshift(conv)
  await selectConversation(conv.id)
  input.value = ''
  drawerOpen.value = false
}

async function refreshConversations() {
  const current = activeId.value
  conversations.value = await listAssistantConversations()
  activeId.value = current
}

function archiveLabel(c) {
  if (c.archiveStatus === 'PROCESSING') return '归档中'
  if (c.archiveStatus === 'SUCCESS') return '已归档'
  if (c.archiveStatus === 'FAILED') return '重试归档'
  return '归档'
}

async function archive(c) {
  if (c.archiveStatus === 'PROCESSING') return
  try {
    await archiveConversation(c.id)
    c.archiveStatus = 'PROCESSING'
    pollArchiveStatus(c.id)
  } catch (e) {
    toast(e.message || '归档失败', 'error')
  }
}

/* 归档是异步的：轮询会话列表，直到最近一次批次不再 PROCESSING */
async function pollArchiveStatus(id, tries = 0) {
  setTimeout(async () => {
    await refreshConversations()
    const c = conversations.value.find(x => x.id === id)
    if (!c) return
    if (c.archiveStatus === 'PROCESSING' && tries < 15) {
      pollArchiveStatus(id, tries + 1)
    } else if (c.archiveStatus === 'SUCCESS') {
      toast('归档完成，记忆已供其他会话使用', 'success')
    } else if (c.archiveStatus === 'FAILED') {
      toast('归档失败，可重新归档', 'error')
    }
  }, 1500)
}

async function askDelete(id) {
  deleteId.value = id
}

async function confirmDelete() {
  if (deleteId.value == null) return
  deleting.value = true
  try {
    await deleteAssistantConversation(deleteId.value)
    const removedActive = deleteId.value === activeId.value
    deleteId.value = null
    await loadConversations(false)
    if (removedActive) {
      if (conversations.value.length) await selectConversation(conversations.value[0].id)
      else {
        activeId.value = null
        messages.value = []
      }
    }
    toast('会话已删除', 'success')
  } finally {
    deleting.value = false
  }
}

async function send() {
  const text = input.value.trim()
  if (!text || streaming.value) return
  if (!activeId.value) {
    try {
      await newConversation()
    } catch {
      return
    }
  }

  const convId = activeId.value
  input.value = ''
  messages.value.push({ id: `local-u-${Date.now()}`, role: 'user', content: text })
  streaming.value = true
  streamText.value = ''
  await scrollToBottom()

  stopStream = streamAssistantChat(convId, text, evt => {
    if (evt.event === 'chunk') {
      streamText.value += evt.data.text || ''
      scrollToBottom()
    } else if (evt.event === 'done') {
      // api.md 7.5：done 的 data 是 { assistantMessageId, content }
      messages.value.push({
        id: evt.data.assistantMessageId || `local-a-${Date.now()}`,
        role: 'assistant',
        content: evt.data.content || streamText.value
      })
      streaming.value = false
      streamText.value = ''
      refreshConversations()
      scrollToBottom()
    } else if (evt.event === 'error') {
      streaming.value = false
      streamText.value = ''
      toast(evt.data?.message || 'AI 回复失败', 'error')
    }
  })
}

function quickAsk(text) {
  input.value = text
  send()
}

async function generateQuestion() {
  try {
    if (!activeId.value) await newConversation()
    generated.value = await generateAssistantQuestion(activeId.value)
    genOpen.value = true
  } catch {
    // 出题接口未实现或模型失败时，拦截器已提示
  }
}

async function saveGenerated(payload) {
  savingQuestion.value = true
  try {
    await createQuestion(payload)
    genOpen.value = false
    generated.value = null
    toast('已保存到题库', 'success')
  } catch {
    // axios 拦截器已提示
  } finally {
    savingQuestion.value = false
  }
}

async function scrollToBottom() {
  await nextTick()
  const el = scrollEl.value
  if (el) el.scrollTop = el.scrollHeight
}

onMounted(() => loadConversations())
onBeforeUnmount(() => stopStream?.())
</script>

<template>
  <div>
    <div class="desktop-only">
      <PageHeader title="AI 助手" subtitle="共享你的全部作答记忆，只影响表达，不影响评分">
        <button class="btn primary" @click="newConversation">新对话</button>
      </PageHeader>
    </div>

    <div class="assistant-layout">
      <div v-if="drawerOpen" class="drawer-mask" @click="drawerOpen = false"></div>
      <aside class="card conv-panel" :class="{ open: drawerOpen }">
        <div class="conv-head">
          <h3>会话</h3>
          <button class="btn primary mobile-only conv-new" @click="newConversation">新对话</button>
          <span class="muted small">{{ conversations.length }}</span>
        </div>
        <div class="conv-list">
          <div
            v-for="c in conversations"
            :key="c.id"
            class="conv-item"
            :class="{ active: c.id === activeId }"
            @click="selectConversation(c.id)"
          >
            <span class="conv-title">{{ c.title }}</span>
            <span class="conv-actions">
              <button
                class="btn-mini archive-btn"
                :class="'archive-' + (c.archiveStatus || 'NONE').toLowerCase()"
                :disabled="c.archiveStatus === 'PROCESSING'"
                @click.stop="archive(c)"
              >
                {{ archiveLabel(c) }}
              </button>
              <button class="btn-mini conv-del" @click.stop="askDelete(c.id)">删除</button>
            </span>
          </div>
          <p v-if="!conversations.length" class="muted small empty-tip">还没有会话</p>
        </div>
      </aside>

      <section class="card chat-panel">
        <header class="chat-head">
          <button class="btn conv-toggle mobile-only" @click="drawerOpen = true">会话</button>
          <div class="chat-title">
            <b>{{ activeConversation?.title || '新对话' }}</b>
            <p class="muted small">记忆按用户共享，不按会话隔离</p>
          </div>
          <button class="btn" :disabled="!activeId" @click="generateQuestion">基于对话出题</button>
        </header>

        <div ref="scrollEl" class="chat-body">
          <div v-if="!activeId" class="chat-empty">
            <p>开始一段对话，AI 会结合你的作答记录回答。</p>
            <button class="btn primary" @click="newConversation">新建对话</button>
          </div>

          <div v-else-if="loading" class="chat-empty">
            <p class="muted">加载中…</p>
          </div>

          <template v-else>
            <div v-if="!messages.length && !streaming" class="chat-empty">
              <p>问点什么？比如：</p>
              <div class="chips">
                <button class="chip chip-btn" @click="quickAsk('我最近哪块最弱？')">
                  我最近哪块最弱？
                </button>
                <button class="chip chip-btn" @click="quickAsk('帮我排一个复习计划')">
                  帮我排一个复习计划
                </button>
              </div>
            </div>

            <div v-for="m in messages" :key="m.id" class="msg" :class="m.role">
              <div class="bubble">{{ m.content }}</div>
            </div>

            <div v-if="streaming" class="msg assistant">
              <div class="bubble typing">{{ streamText }}</div>
            </div>
          </template>
        </div>

        <footer class="composer">
          <textarea
            v-model="input"
            rows="2"
            maxlength="2000"
            placeholder="说说你在想什么…（Enter 发送，Shift+Enter 换行）"
            @keydown.enter.exact.prevent="send"
          ></textarea>
          <button class="btn primary" :disabled="streaming || !input.trim()" @click="send">
            {{ streaming ? '回复中…' : '发送' }}
          </button>
        </footer>
      </section>
    </div>

    <QuestionFormDialog
      :open="genOpen"
      :initial="generatedForm"
      heading="AI 出的题"
      :saving="savingQuestion"
      @close="genOpen = false"
      @submit="saveGenerated"
    />

    <ConfirmDialog
      :open="deleteId != null"
      title="删除会话"
      message="删除后这段对话不再出现在列表里，历史消息与归档批次一并清除；已归档的记忆和画像会保留。"
      confirm-text="删除"
      danger
      :loading="deleting"
      @cancel="deleteId = null"
      @confirm="confirmDelete"
    />
  </div>
</template>
