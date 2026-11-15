import { reactive } from 'vue'

/**
 * 极简登录态。项目只有 token 和昵称两个值，用不着 Pinia。
 * 数据源以 localStorage 为准，刷新页面不丢。
 */
export const auth = reactive({
  token: localStorage.getItem('token') || '',
  nickname: localStorage.getItem('nickname') || '',
  uid: localStorage.getItem('uid') || '',

  save(data) {
    this.token = data.token || ''
    this.nickname = data.nickname || ''
    this.uid = data.uid || ''
    localStorage.setItem('token', this.token)
    localStorage.setItem('nickname', this.nickname)
    localStorage.setItem('uid', this.uid)
  },

  clear() {
    this.token = ''
    this.nickname = ''
    this.uid = ''
    localStorage.removeItem('token')
    localStorage.removeItem('nickname')
    localStorage.removeItem('uid')
  },

  get loggedIn() {
    return !!this.token
  }
})
