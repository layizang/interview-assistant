<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  filters: { type: Object, required: true }
})

const emit = defineEmits(['search'])

const CATEGORIES = ['Java', 'MySQL', 'Redis', '算法', '项目']

/* 手机上默认收起筛选条件，只留搜索框和一个「筛选」按钮 */
const open = ref(false)

const hasFilter = computed(
  () => !!(props.filters.category || props.filters.difficulty || props.filters.favorited)
)

function toggle() {
  open.value = !open.value
}

function apply() {
  open.value = false
  emit('search')
}
</script>

<template>
  <div class="toolbar" :class="{ 'filters-open': open }">
    <input v-model="filters.keyword" placeholder="搜索标题/正文" @keyup.enter="$emit('search')">

    <button class="btn filter-toggle mobile-only" :class="{ 'is-active': hasFilter }" @click="toggle">
      筛选<span v-if="hasFilter"> ·</span>
      <span class="caret" :class="{ up: open }">▾</span>
    </button>

    <div class="filter-body">
      <select v-model="filters.category" @change="$emit('search')">
        <option value="">全部分类</option>
        <option v-for="c in CATEGORIES" :key="c" :value="c">{{ c }}</option>
      </select>

      <select v-model="filters.difficulty" @change="$emit('search')">
        <option value="">全部难度</option>
        <option value="1">简单</option>
        <option value="2">中等</option>
        <option value="3">困难</option>
      </select>

      <label class="inline-check">
        <input v-model="filters.favorited" type="checkbox" @change="$emit('search')"> 只看收藏
      </label>

      <button class="btn desktop-only" @click="$emit('search')">筛选</button>
      <button class="btn primary mobile-only" @click="apply">应用</button>
    </div>
  </div>
</template>
