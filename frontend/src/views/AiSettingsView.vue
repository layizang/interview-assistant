<script setup>
import { onMounted, reactive, ref } from 'vue'
import PageHeader from '@/components/PageHeader.vue'
import ConfirmDialog from '@/components/ConfirmDialog.vue'
import { toast } from '@/stores/toast'
import {
  clearImpressions,
  deleteImpression,
  favoriteImpression,
  getAssistantProfile,
  listImpressions,
  saveAssistantProfile,
  unfavoriteImpression
} from '@/api/assistant'
import {
  clearEmbeddingConfig,
  clearLlmConfig,
  getEmbeddingConfig,
  getLlmConfig,
  saveEmbeddingConfig,
  saveLlmConfig,
  testEmbeddingConfig,
  testLlmConfig
} from '@/api/settings'

const form = reactive({ callMe: '', background: '', toneExtra: '', personaExtra: '' })
const saving = ref(false)

const llm = reactive({ configured: false, baseUrl: '', model: '', apiKeyMasked: '' })
const llmForm = reactive({ baseUrl: '', model: '', apiKey: '' })
const llmBusy = ref(false)
const llmTesting = ref(false)
const clearLlmOpen = ref(false)

const emb = reactive({ configured: false, baseUrl: '', model: '', apiKeyMasked: '' })
const embForm = reactive({ baseUrl: '', model: '', apiKey: '' })
const embBusy = ref(false)
const embTesting = ref(false)
const clearEmbOpen = ref(false)

const impressions = ref([])
const impressionBusy = ref(false)

const clearProfileOpen = ref(false)
const clearImpressionsOpen = ref(false)

function emptyForm() {
  return { callMe: '', background: '', toneExtra: '', personaExtra: '' }
}

async function load() {
  // 画像/API 配置加载失败不拖累人格配置的展示
  const [profile, list, llmConfig, embConfig] = await Promise.all([
    getAssistantProfile(),
    listImpressions().catch(() => []),
    getLlmConfig().catch(() => null),
    getEmbeddingConfig().catch(() => null)
  ])
  Object.assign(form, emptyForm(), profile || {})
  impressions.value = list
  applyLlm(llmConfig)
  applyEmb(embConfig)
}

function applyLlm(config) {
  Object.assign(llm, { configured: false, baseUrl: '', model: '', apiKeyMasked: '' }, config || {})
  llmForm.baseUrl = llm.baseUrl || ''
  llmForm.model = llm.model || ''
  llmForm.apiKey = ''
}

async function saveLlm() {
  llmBusy.value = true
  try {
    const data = await saveLlmConfig({
      baseUrl: llmForm.baseUrl.trim(),
      model: llmForm.model.trim(),
      apiKey: llmForm.apiKey.trim()
    })
    applyLlm(data)
    toast('API 配置已保存', 'success')
  } finally {
    llmBusy.value = false
  }
}

async function testLlm() {
  llmTesting.value = true
  try {
    await testLlmConfig({
      baseUrl: llmForm.baseUrl.trim(),
      model: llmForm.model.trim(),
      apiKey: llmForm.apiKey.trim()
    })
    toast('连接成功，模型可用', 'success')
  } finally {
    llmTesting.value = false
  }
}

async function confirmClearLlm() {
  llmBusy.value = true
  try {
    await clearLlmConfig()
    applyLlm(null)
    clearLlmOpen.value = false
    toast('已清除 API 配置', 'success')
  } finally {
    llmBusy.value = false
  }
}

function applyEmb(config) {
  Object.assign(emb, { configured: false, baseUrl: '', model: '', apiKeyMasked: '' }, config || {})
  embForm.baseUrl = emb.baseUrl || ''
  embForm.model = emb.model || ''
  embForm.apiKey = ''
}

async function saveEmb() {
  embBusy.value = true
  try {
    const data = await saveEmbeddingConfig({
      baseUrl: embForm.baseUrl.trim(),
      model: embForm.model.trim(),
      apiKey: embForm.apiKey.trim()
    })
    applyEmb(data)
    toast('Embedding 配置已保存', 'success')
  } finally {
    embBusy.value = false
  }
}

async function testEmb() {
  embTesting.value = true
  try {
    await testEmbeddingConfig({
      baseUrl: embForm.baseUrl.trim(),
      model: embForm.model.trim(),
      apiKey: embForm.apiKey.trim()
    })
    toast('连接成功，embedding 可用', 'success')
  } finally {
    embTesting.value = false
  }
}

async function confirmClearEmb() {
  embBusy.value = true
  try {
    await clearEmbeddingConfig()
    applyEmb(null)
    clearEmbOpen.value = false
    toast('已清除 Embedding 配置', 'success')
  } finally {
    embBusy.value = false
  }
}

async function saveProfile() {
  saving.value = true
  try {
    await saveAssistantProfile({
      callMe: form.callMe.trim(),
      background: form.background.trim(),
      toneExtra: form.toneExtra.trim(),
      personaExtra: form.personaExtra.trim()
    })
    toast('人格设置已保存', 'success')
  } finally {
    saving.value = false
  }
}

async function confirmClearProfile() {
  saving.value = true
  try {
    await saveAssistantProfile(emptyForm())
    Object.assign(form, emptyForm())
    clearProfileOpen.value = false
    toast('已清空人格设置', 'success')
  } finally {
    saving.value = false
  }
}

async function toggleFavorite(item) {
  impressionBusy.value = true
  try {
    if (item.favorited) await unfavoriteImpression(item.id)
    else await favoriteImpression(item.id)
    item.favorited = !item.favorited
    toast(item.favorited ? '已收藏，之后聊天会一直带上这条' : '已取消收藏', 'success')
  } finally {
    impressionBusy.value = false
  }
}

async function removeImpression(id) {
  impressionBusy.value = true
  try {
    await deleteImpression(id)
    impressions.value = await listImpressions()
  } catch {
    // 画像接口未实现时由拦截器提示
  } finally {
    impressionBusy.value = false
  }
}

async function confirmClearImpressions() {
  impressionBusy.value = true
  try {
    const { deleted } = await clearImpressions()
    impressions.value = await listImpressions()
    clearImpressionsOpen.value = false
    toast(`已清空 ${deleted} 条画像`, 'success')
  } catch {
    // 画像接口未实现时由拦截器提示
  } finally {
    impressionBusy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <RouterLink class="back mobile-only" to="/profile">← 我的</RouterLink>
    <PageHeader title="AI 设置" subtitle="API 配置、人格和画像都在这里；每个账号用自己的模型额度" />

    <section class="card settings-card">
      <div class="settings-head">
        <h3>API 配置</h3>
        <button
          v-if="llm.configured"
          class="btn-mini"
          :disabled="llmBusy"
          @click="clearLlmOpen = true"
        >
          清除配置
        </button>
      </div>
      <p class="muted small">
        每个账号填写自己的 OpenAI 兼容端点、API Key 和模型。Key 提交后 AES 加密存库，
        页面只回显掩码，不会返回明文；清除后所有 AI 功能暂停。
      </p>
      <p v-if="!llm.configured" class="muted small">
        尚未配置：答题评估、聊天、出题、归档都不能使用。
      </p>
      <p v-else class="muted small">
        已配置，当前 Key：{{ llm.apiKeyMasked }}
      </p>

      <div class="form-row">
        <label>Base URL
          <input v-model="llmForm.baseUrl" maxlength="255" placeholder="https://api.deepseek.com">
        </label>
        <label>模型
          <input v-model="llmForm.model" maxlength="100" placeholder="deepseek-flash">
        </label>
      </div>

      <label>API Key
        <input
          v-model="llmForm.apiKey"
          type="password"
          autocomplete="new-password"
          maxlength="512"
          :placeholder="llm.configured ? '留空表示不修改已保存的 Key' : 'sk-...'"
        >
      </label>

      <div class="settings-actions">
        <button class="btn primary" :disabled="llmBusy" @click="saveLlm">
          {{ llmBusy ? '保存中…' : '保存 API 配置' }}
        </button>
        <button class="btn" :disabled="llmTesting" @click="testLlm">
          {{ llmTesting ? '测试中…' : '测试连接' }}
        </button>
      </div>
    </section>

    <section class="card settings-card">
      <div class="settings-head">
        <h3>Embedding 配置（可选）</h3>
        <button
          v-if="emb.configured"
          class="btn-mini"
          :disabled="embBusy"
          @click="clearEmbOpen = true"
        >
          清除配置
        </button>
      </div>
      <p class="muted small">
        只用于画像相似度匹配：判断两次归档里的判断是不是同一个特征。不填也能用，退回字符相似度。
        DeepSeek 没有 embedding 接口，需要另填一个 OpenAI 兼容服务；Key 同样加密存库、只回显掩码。
      </p>
      <p v-if="!emb.configured" class="muted small">尚未配置：画像匹配使用字符相似度。</p>
      <p v-else class="muted small">已配置，当前 Key：{{ emb.apiKeyMasked }}</p>

      <div class="form-row">
        <label>Base URL
          <input v-model="embForm.baseUrl" maxlength="255" placeholder="https://api.siliconflow.cn/v1">
        </label>
        <label>模型
          <input v-model="embForm.model" maxlength="100" placeholder="BAAI/bge-m3">
        </label>
      </div>

      <label>API Key
        <input
          v-model="embForm.apiKey"
          type="password"
          autocomplete="new-password"
          maxlength="512"
          :placeholder="emb.configured ? '留空表示不修改已保存的 Key' : 'sk-...'"
        >
      </label>

      <div class="settings-actions">
        <button class="btn primary" :disabled="embBusy" @click="saveEmb">
          {{ embBusy ? '保存中…' : '保存 Embedding 配置' }}
        </button>
        <button class="btn" :disabled="embTesting" @click="testEmb">
          {{ embTesting ? '测试中…' : '测试连接' }}
        </button>
      </div>
    </section>

    <section class="card settings-card">
      <div class="settings-head">
        <h3>人格设置</h3>
        <button class="btn-mini" :disabled="saving" @click="clearProfileOpen = true">一键清空</button>
      </div>
      <p class="muted small">
        只影响 AI 说话的语气和称呼，不影响四维评分、短板判定和统计结果；人格优先于 AI 画像。
        四项合计不超过 500 字，全部留空时 AI 自然发挥。
      </p>

      <div class="form-row">
        <label>AI 怎么称呼你
          <input v-model="form.callMe" maxlength="32" placeholder="比如：小陈">
        </label>
        <label>你的背景 / 目标
          <input v-model="form.background" maxlength="300" placeholder="一名想做 Java 后端开发的大学生">
        </label>
      </div>

      <label>语气补充
        <textarea
          v-model="form.toneExtra"
          rows="2"
          maxlength="200"
          placeholder="比如：多用反问，少用感叹号"
        ></textarea>
      </label>

      <label>人设补充
        <textarea
          v-model="form.personaExtra"
          rows="3"
          maxlength="300"
          placeholder="比如：像一个有几年经验的同事，不端着"
        ></textarea>
      </label>

      <div class="settings-actions">
        <button class="btn primary" :disabled="saving" @click="saveProfile">
          {{ saving ? '保存中…' : '保存人格' }}
        </button>
      </div>
    </section>

    <section class="card settings-card">
      <div class="settings-head">
        <h3>AI 眼中的你</h3>
        <button
          class="btn-mini"
          :disabled="!impressions.length || impressionBusy"
          @click="clearImpressionsOpen = true"
        >
          清空全部
        </button>
      </div>
      <p class="muted small">
        AI 从对话归档里推断的印象，可能有误；只能删除，不能编辑。同一特征要在多次归档里反复出现
        （默认 3 次）才会显示在这里，未达门槛的候选完全隐藏。收藏的条目每次聊天都会带上（最多 20 条），
        未收藏的每次随机带上几条。删除后下次归档可能重新写回。
      </p>

      <ul v-if="impressions.length" class="impression-list">
        <li v-for="i in impressions" :key="i.id" :class="{ fav: i.favorited }">
          <span>{{ i.content }}</span>
          <time class="muted small">{{ i.createTime }}</time>
          <button class="btn-mini" :disabled="impressionBusy" @click="toggleFavorite(i)">
            {{ i.favorited ? '取消收藏' : '收藏' }}
          </button>
          <button class="btn-mini" :disabled="impressionBusy" @click="removeImpression(i.id)">删除</button>
        </li>
      </ul>
      <p v-else class="muted small">还没有已生效的画像：同一特征被多次归档印证后才会出现在这里。</p>
    </section>

    <ConfirmDialog
      :open="clearLlmOpen"
      title="清除 API 配置"
      message="清除后答题评估、聊天、出题、归档都会不可用，直到重新填写 Base URL、API Key 和模型。"
      confirm-text="清除"
      danger
      :loading="llmBusy"
      @cancel="clearLlmOpen = false"
      @confirm="confirmClearLlm"
    />

    <ConfirmDialog
      :open="clearEmbOpen"
      title="清除 Embedding 配置"
      message="清除后画像匹配退回字符相似度，归档不受影响；需要重新填写 Base URL、API Key 和模型才能再启用向量匹配。"
      confirm-text="清除"
      danger
      :loading="embBusy"
      @cancel="clearEmbOpen = false"
      @confirm="confirmClearEmb"
    />

    <ConfirmDialog
      :open="clearProfileOpen"
      title="清空人格设置"
      message="四项人格描述会全部清空，之后 AI 自然发挥；已归档的记忆与画像不受影响。"
      confirm-text="清空"
      danger
      :loading="saving"
      @cancel="clearProfileOpen = false"
      @confirm="confirmClearProfile"
    />

    <ConfirmDialog
      :open="clearImpressionsOpen"
      title="清空 AI 画像"
      message="AI 对你的判断会全部删除，下次归档重新积累；已归档的记忆条目不受影响。"
      confirm-text="清空"
      danger
      :loading="impressionBusy"
      @cancel="clearImpressionsOpen = false"
      @confirm="confirmClearImpressions"
    />
  </div>
</template>
