<script setup>
defineProps({
  filters: { type: Object, required: true }
})

defineEmits(['search'])

const CATEGORIES = ['Java', 'MySQL', 'Redis', '算法', '项目']
</script>

<template>
  <div class="toolbar">
    <input v-model="filters.keyword" placeholder="搜索标题/正文" @keyup.enter="$emit('search')">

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

    <button class="btn" @click="$emit('search')">筛选</button>
  </div>
</template>
