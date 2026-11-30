import { http } from './index'

/** 用户自己的 LLM 配置；API Key 只提交、不回显明文 */
export const getLlmConfig = () => http.get('/settings/llm')
export const saveLlmConfig = data => http.put('/settings/llm', data)
export const clearLlmConfig = () => http.delete('/settings/llm')
/** 测试连接可能等模型响应，单独放宽超时 */
export const testLlmConfig = data => http.post('/settings/llm/test', data, { timeout: 100000 })
