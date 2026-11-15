import { reactive } from 'vue'

/** 当前显示的提示，App.vue 渲染它 */
export const toasts = reactive([])

let seq = 0

/**
 * 弹出提示。
 * @param {string} message 文案
 * @param {'error'|'success'} type
 * @param {number} duration 毫秒
 */
export function toast(message, type = 'error', duration = 3000) {
  if (!message) return
  const id = ++seq
  toasts.push({ id, message, type })
  setTimeout(() => {
    const i = toasts.findIndex(t => t.id === id)
    if (i >= 0) toasts.splice(i, 1)
  }, duration)
}
