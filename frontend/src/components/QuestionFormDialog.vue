<script setup>
import { reactive, watch } from 'vue'

const props = defineProps({
  open: { type: Boolean, default: false },
  initial: { type: Object, default: null },
  saving: { type: Boolean, default: false },
  heading: { type: String, default: '' }
})

const emit = defineEmits(['close', 'submit'])

const CATEGORIES = ['Java', 'MySQL', 'Redis', '算法', '项目']

function emptyForm() {
  return { title: '', content: '', category: 'Java', difficulty: 2, tagNames: '', source: '' }
}

const form = reactive(emptyForm())

watch(
  () => [props.open, props.initial],
  ([open]) => {
    if (!open) return
    Object.assign(form, emptyForm(), props.initial || {})
  },
  { immediate: true }
)

function submit() {
  emit('submit', {
    title: form.title.trim(),
    content: form.content.trim(),
    category: form.category,
    difficulty: Number(form.difficulty),
    source: form.source.trim(),
    tagNames: form.tagNames.split(',').map(s => s.trim()).filter(Boolean)
  })
}
</script>

<template>
  <div v-if="open" class="modal-mask" @click.self="!saving && emit('close')">
    <form class="card modal" @submit.prevent="submit">
      <div class="modal-head">
        <h3>{{ heading || (initial ? '编辑题目' : '新增题目') }}</h3>
        <button type="button" class="icon-btn" :disabled="saving" @click="emit('close')">×</button>
      </div>

      <label>标题<input v-model="form.title" required maxlength="200"></label>
      <label>题目内容<textarea v-model="form.content" rows="5" required></textarea></label>

      <div class="form-row">
        <label>分类
          <select v-model="form.category">
            <option v-for="c in CATEGORIES" :key="c">{{ c }}</option>
          </select>
        </label>
        <label>难度
          <select v-model="form.difficulty">
            <option :value="1">简单</option>
            <option :value="2">中等</option>
            <option :value="3">困难</option>
          </select>
        </label>
      </div>

      <label>标签（逗号分隔）<input v-model="form.tagNames" placeholder="并发,JUC"></label>
      <label>来源<input v-model="form.source" placeholder="字节一面"></label>

      <div class="modal-actions">
        <button type="button" class="btn" :disabled="saving" @click="emit('close')">取消</button>
        <button type="submit" class="btn primary" :disabled="saving">{{ saving ? '保存中…' : '保存' }}</button>
      </div>
    </form>
  </div>
</template>
